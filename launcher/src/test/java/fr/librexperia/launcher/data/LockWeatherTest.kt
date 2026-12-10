package fr.librexperia.launcher.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Lecture du temps partagé par l'app Météo (fournisseur simulé). */
@RunWith(RobolectricTestRunner::class)
class LockWeatherTest {
    class FakeWeather : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor =
            MatrixCursor(arrayOf("place", "temperature", "min", "max", "code", "is_day", "label", "fetched_at")).apply {
                FakeWeather.rows?.forEach { addRow(it) }
            }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

        companion object { var rows: List<Array<Any?>>? = null }
    }

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun noProviderMeansNoWeather() {
        assertNull(LockWeather.load(context))
    }

    @Test fun readsFreshWeather() {
        val now = 1_000_000_000L
        FakeWeather.rows = listOf(arrayOf("Lyon", -2, -5, 4, 3, 1, "Couvert", now - 60_000))
        Robolectric.setupContentProvider(FakeWeather::class.java, "fr.librexperia.weather.current")
        val w = LockWeather.load(context, now)!!
        assertEquals("Lyon", w.place)
        assertEquals(-2, w.temperature)
        assertEquals(-5, w.min)
        assertEquals(4, w.max)
        assertEquals(1f / 3f, w.fraction!!, 0.001f)
    }

    @Test fun ignoresStaleWeather() {
        val now = 1_000_000_000L
        FakeWeather.rows = listOf(arrayOf("Lyon", 10, 5, 15, 0, 1, "Ensoleillé", now - LockWeather.MAX_AGE_MILLIS - 1))
        Robolectric.setupContentProvider(FakeWeather::class.java, "fr.librexperia.weather.current")
        assertNull(LockWeather.load(context, now))
    }

    @Test fun missingRangeHasNoFraction() {
        assertNull(LockWeather("x", 3, null, null, "", 0).fraction)
        assertEquals(0.5f, LockWeather("x", 3, 3, 3, "", 0).fraction!!, 0f)
    }
}
