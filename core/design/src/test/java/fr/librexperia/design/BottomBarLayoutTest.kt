package fr.librexperia.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Barre du bas (onglets, outils) : le corps de l'app ne doit jamais passer dessous,
 * quelle que soit la hauteur réelle de la barre (navigation par gestes ou à 3 boutons).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// Écran du Xperia 10 IV (1080 × 2520, ~411 × 958 dp).
@Config(qualifiers = "w411dp-h958dp-xxhdpi")
class BottomBarLayoutTest {
    @get:Rule val compose = createComposeRule()

    /** Barre d'onglets de 64 dp + marge 12 dp + [nav] (barre de navigation d'Android simulée). */
    private fun tabBar(nav: Dp): @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().padding(bottom = nav).padding(start = 12.dp, end = 12.dp, bottom = 12.dp).height(64.dp).testTag("bar"))
    }

    private fun showList(nav: Dp, count: Int = 80) {
        compose.setContent {
            LibreTheme {
                LibreBottomBarLayout(bottomBar = tabBar(nav)) {
                    LazyColumn(Modifier.fillMaxSize().testTag("list"), contentPadding = PaddingValues(bottom = bottomBarClearance())) {
                        items((0 until count).toList()) { i -> Text("Ligne $i", Modifier.fillMaxWidth().height(56.dp).testTag("row$i")) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun assertAboveBar(tag: String) {
        val barTop = compose.onNodeWithTag(BottomBarTags.Bar).getUnclippedBoundsInRoot().top
        val bottom = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().bottom
        assertTrue("$tag se termine à $bottom, sous la barre du bas qui commence à $barTop", bottom <= barTop)
    }

    @Test fun contentStopsAboveTabBarWithGestureNavigation() {
        showList(nav = 24.dp)
        assertAboveBar(BottomBarTags.Content)
        assertAboveBar("list")
    }

    @Test fun contentStopsAboveTabBarWithThreeButtonNavigation() {
        showList(nav = 48.dp)
        assertAboveBar(BottomBarTags.Content)
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val content = compose.onNodeWithTag(BottomBarTags.Content).getUnclippedBoundsInRoot()
        // 958 dp - (64 + 12 + 48) dp de barre.
        assertEquals((root.bottom - 124.dp).value, content.bottom.value, 0.5f)
    }

    @Test fun lastRowIsFullyVisibleAboveTheBar() {
        showList(nav = 48.dp)
        compose.onNodeWithTag("list").performScrollToIndex(79)
        compose.waitForIdle()
        assertAboveBar("row79")
    }

    @Test fun barIsAtTheBottomOfTheScreen() {
        showList(nav = 24.dp)
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val bar = compose.onNodeWithTag(BottomBarTags.Bar).getUnclippedBoundsInRoot()
        assertEquals(root.bottom.value, bar.bottom.value, 0.5f)
        assertEquals((64 + 12 + 24).toFloat(), (bar.bottom - bar.top).value, 0.5f)
    }

    @Test fun hiddenBarGivesFullHeightAndZeroLocal() {
        var visible by mutableStateOf(true)
        var seen = (-1).dp
        compose.setContent {
            LibreTheme {
                LibreBottomBarLayout(bottomBar = { if (visible) Box(Modifier.fillMaxWidth().height(80.dp)) }) {
                    seen = LocalBottomBarHeight.current
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        compose.waitForIdle()
        assertEquals(80f, seen.value, 0.5f)
        visible = false
        compose.waitForIdle()
        assertEquals(0f, seen.value, 0.01f)
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val content = compose.onNodeWithTag(BottomBarTags.Content).getUnclippedBoundsInRoot()
        assertEquals(root.bottom.value, content.bottom.value, 0.5f)
    }

    @Test fun clearanceIsSmallWhenABarIsPresent() {
        var clearance = 0.dp
        compose.setContent {
            LibreTheme {
                LibreBottomBarLayout(bottomBar = { Box(Modifier.fillMaxWidth().height(80.dp)) }) {
                    clearance = bottomBarClearance(extra = 16.dp, whenNoBar = 80.dp)
                }
            }
        }
        compose.waitForIdle()
        assertEquals(16f, clearance.value, 0.01f)
    }
}
