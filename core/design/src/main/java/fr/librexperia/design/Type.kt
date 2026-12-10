package fr.librexperia.design

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Inter, sous licence SIL Open Font License 1.1 (voir core/design/FONTS-LICENSE.md). */
val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

@Immutable
data class LibreTypography(
    val largeTitle: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.4).sp),
    val title: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    val headline: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    val body: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 15.5.sp, lineHeight = 21.sp),
    val bodyStrong: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, lineHeight = 21.sp),
    val callout: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp),
    val footnote: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 17.sp),
    val caption: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 14.sp),
    val sectionHeader: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.3.sp),
    val display: TextStyle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Light, fontSize = 84.sp, lineHeight = 90.sp, letterSpacing = (-2).sp),
)

val LocalLibreTypography = staticCompositionLocalOf { LibreTypography() }

internal fun materialTypography(t: LibreTypography) = Typography(
    displayLarge = t.display,
    headlineLarge = t.largeTitle,
    titleLarge = t.title,
    titleMedium = t.headline,
    bodyLarge = t.body,
    bodyMedium = t.callout,
    bodySmall = t.footnote,
    labelLarge = t.bodyStrong,
    labelMedium = t.caption,
    labelSmall = t.caption,
)
