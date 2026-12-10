package fr.librexperia.calculator.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import fr.librexperia.calculator.CalculatorActivity
import fr.librexperia.calculator.HistoryStore
import fr.librexperia.calculator.R

/** Widget 2 × 2 : dernier calcul ; une touche ouvre la calculatrice. */
class CalculatorWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = views(context)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CalculatorWidget::class.java))
            if (ids.isEmpty()) return
            val views = views(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun views(context: Context): RemoteViews {
            val last = HistoryStore(context).last()
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, CalculatorActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return RemoteViews(context.packageName, R.layout.widget_calculator).apply {
                setTextViewText(R.id.widget_expression, last?.expression ?: context.getString(R.string.widget_empty))
                setTextViewText(R.id.widget_result, last?.result ?: "0")
                setOnClickPendingIntent(R.id.widget_root, open)
            }
        }
    }
}
