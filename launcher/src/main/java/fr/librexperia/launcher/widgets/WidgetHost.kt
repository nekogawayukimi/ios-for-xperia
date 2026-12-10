package fr.librexperia.launcher.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import fr.librexperia.launcher.data.HomeItem
import kotlin.math.abs
import kotlin.math.ceil

/** Taille proposée pour un widget (en cases), avec son nom à la manière d'iOS. */
data class WidgetSize(val spanX: Int, val spanY: Int, val label: String)

/**
 * Vue d'un widget : détecte l'appui long sans gêner les boutons du widget, et
 * coupe toute interaction en mode édition (le launcher gère alors le glisser).
 */
class LibreWidgetHostView(context: Context) : AppWidgetHostView(context) {
    var onLongPress: (() -> Unit)? = null
    var editing = false

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false
    private val longPressRunnable = Runnable {
        if (parent != null && isAttachedToWindow) {
            longPressed = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLongPress?.invoke()
            // Annule l'appui en cours dans le widget pour ne pas déclencher de clic.
            val cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (editing) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longPressed = false
                downX = ev.x; downY = ev.y
                postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) removeCallbacks(longPressRunnable)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longPressRunnable)
        }
        return longPressed
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (editing || longPressed) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                removeCallbacks(longPressRunnable)
                longPressed = false
            }
            return true
        }
        // Zone sans bouton : l'appui long doit quand même être détecté.
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y
                postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                return true
            }
            MotionEvent.ACTION_MOVE -> if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) removeCallbacks(longPressRunnable)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longPressRunnable)
        }
        return super.onTouchEvent(event)
    }

    /** Taille réelle donnée au widget, pour qu'il choisisse sa mise en page. */
    fun setSizeDp(widthDp: Float, heightDp: Float) {
        runCatching { updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp))) }
    }
}

/** Hôte des widgets Android du launcher. */
class WidgetHost(private val context: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)

    val host = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
            LibreWidgetHostView(context)
    }

    private val views = HashMap<Int, LibreWidgetHostView>()

    fun startListening() = runCatching { host.startListening() }
    fun stopListening() = runCatching { host.stopListening() }

    fun info(appWidgetId: Int): AppWidgetProviderInfo? = runCatching { manager.getAppWidgetInfo(appWidgetId) }.getOrNull()

    /** Vue du widget, réutilisée d'une composition à l'autre. */
    fun viewFor(appWidgetId: Int): LibreWidgetHostView? {
        val info = info(appWidgetId) ?: return null
        val v = views.getOrPut(appWidgetId) { host.createView(context, appWidgetId, info) as LibreWidgetHostView }
        (v.parent as? ViewGroup)?.removeView(v)
        return v
    }

    fun providers(): List<AppWidgetProviderInfo> = runCatching { manager.installedProviders }.getOrDefault(emptyList())
        .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }

    fun allocate(): Int = host.allocateAppWidgetId()

    fun bindIfAllowed(appWidgetId: Int, provider: ComponentName): Boolean =
        runCatching { manager.bindAppWidgetIdIfAllowed(appWidgetId, provider) }.getOrDefault(false)

    fun delete(appWidgetId: Int) {
        views.remove(appWidgetId)
        runCatching { host.deleteAppWidgetId(appWidgetId) }
    }

    /** Libère les widgets alloués mais absents de la disposition (ajouts annulés, plantages). */
    fun deleteOrphans(used: Set<Int>) {
        runCatching { host.appWidgetIds }.getOrNull()?.forEach { if (it !in used) delete(it) }
    }

    fun isReconfigurable(info: AppWidgetProviderInfo): Boolean =
        info.configure != null && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0

    fun needsConfiguration(info: AppWidgetProviderInfo): Boolean =
        info.configure != null && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0

    /**
     * Tailles proposées (Petit 2 × 2, Moyen 4 × 2, Grand 4 × 4, bandeaux…), filtrées
     * selon les limites déclarées par le widget. [cellW] et [cellH] en dp.
     */
    fun sizesFor(info: AppWidgetProviderInfo, cols: Int, rows: Int, cellW: Float, cellH: Float): List<WidgetSize> {
        val d = context.resources.displayMetrics.density
        val hResize = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
        val vResize = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
        val minW = (if (hResize && info.minResizeWidth > 0) info.minResizeWidth else info.minWidth) / d
        val minH = (if (vResize && info.minResizeHeight > 0) info.minResizeHeight else info.minHeight) / d
        val maxW = if (info.maxResizeWidth > 0) info.maxResizeWidth / d else Float.MAX_VALUE
        val maxH = if (info.maxResizeHeight > 0) info.maxResizeHeight / d else Float.MAX_VALUE
        val full = cols
        val candidates = listOf(
            WidgetSize(2, 2, "Petit"),
            WidgetSize(full, 2, "Moyen"),
            WidgetSize(full, 4, "Grand"),
            WidgetSize(full, 1, "Bandeau"),
            WidgetSize(2, 1, "Mini"),
            WidgetSize(1, 1, "Case"),
        ).distinct().filter { it.spanX <= cols && it.spanY <= rows }
        val ok = candidates.filter { s ->
            val w = s.spanX * cellW - 8
            val h = s.spanY * cellH - 8
            w >= minW * 0.9f && h >= minH * 0.9f && w <= maxW * 1.1f + cellW && h <= maxH * 1.1f + cellH &&
                (hResize || s.spanX == defaultSpanX(info, cellW, cols)) &&
                (vResize || s.spanY == defaultSpanY(info, cellH, rows))
        }
        return ok.ifEmpty { listOf(WidgetSize(defaultSpanX(info, cellW, cols), defaultSpanY(info, cellH, rows), "Taille d'origine")) }
    }

    fun defaultSpanX(info: AppWidgetProviderInfo, cellW: Float, cols: Int): Int {
        if (info.targetCellWidth > 0) return info.targetCellWidth.coerceIn(1, cols)
        val d = context.resources.displayMetrics.density
        return ceil((info.minWidth / d) / cellW).toInt().coerceIn(1, cols)
    }

    fun defaultSpanY(info: AppWidgetProviderInfo, cellH: Float, rows: Int): Int {
        if (info.targetCellHeight > 0) return info.targetCellHeight.coerceIn(1, rows)
        val d = context.resources.displayMetrics.density
        return ceil((info.minHeight / d) / cellH).toInt().coerceIn(1, rows)
    }

    fun newItem(appWidgetId: Int, info: AppWidgetProviderInfo, size: WidgetSize) =
        HomeItem.Widget(appWidgetId, info.provider.flattenToString(), size.spanX, size.spanY)

    companion object {
        const val HOST_ID = 0x4C58 // « LX »
    }
}
