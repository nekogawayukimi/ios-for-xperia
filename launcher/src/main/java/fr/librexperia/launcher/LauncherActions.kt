package fr.librexperia.launcher

import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import fr.librexperia.launcher.data.AppKey

/** Lancements depuis le launcher, avec l'animation de départ depuis l'icône. */
object LauncherActions {

    /**
     * Zoom d'ouverture : la fenêtre de l'app grandit depuis les bornes exactes de
     * l'icône (makeScaleUpAnimation), comme le zoom d'iOS. Le zoom inverse à la
     * fermeture est dessiné par le launcher lui-même (voir ZoomBackOverlay).
     */
    fun revealOptions(view: View?, bounds: Rect?): Bundle? {
        if (view == null || bounds == null || bounds.isEmpty) return null
        val loc = IntArray(2)
        view.getLocationInWindow(loc)
        return ActivityOptions.makeScaleUpAnimation(
            view, bounds.left - loc[0], bounds.top - loc[1], bounds.width(), bounds.height(),
        ).toBundle()
    }

    fun launch(context: Context, key: AppKey, view: View? = null, bounds: Rect? = null): Boolean {
        val app = LibreLauncherApp.instance
        val user = app.apps.userForSerial(key.userSerial) ?: return false
        val la = context.getSystemService(LauncherApps::class.java)
        return try {
            la.startMainActivity(android.content.ComponentName(key.packageName, key.className), user, bounds, revealOptions(view, bounds))
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Impossible d'ouvrir l'app", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun shortcuts(context: Context, key: AppKey): List<ShortcutInfo> {
        val la = context.getSystemService(LauncherApps::class.java)
        if (!la.hasShortcutHostPermission()) return emptyList()
        val user = LibreLauncherApp.instance.apps.userForSerial(key.userSerial) ?: return emptyList()
        val q = LauncherApps.ShortcutQuery()
            .setPackage(key.packageName)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
        return runCatching { la.getShortcuts(q, user).orEmpty() }.getOrDefault(emptyList())
            .filter { it.isEnabled && (it.activity == null || it.activity?.className == key.className) }
            .sortedBy { it.rank }
            .take(4)
    }

    fun startShortcut(context: Context, s: ShortcutInfo, view: View?, bounds: Rect?) {
        val la = context.getSystemService(LauncherApps::class.java)
        runCatching { la.startShortcut(s, bounds, revealOptions(view, bounds)) }
    }

    fun appInfo(context: Context, key: AppKey, view: View?, bounds: Rect?) {
        val la = context.getSystemService(LauncherApps::class.java)
        val user = LibreLauncherApp.instance.apps.userForSerial(key.userSerial) ?: return
        runCatching { la.startAppDetailsActivity(android.content.ComponentName(key.packageName, key.className), user, bounds, revealOptions(view, bounds)) }
    }

    fun uninstall(context: Context, key: AppKey) {
        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:${key.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        safeStart(context, i)
    }

    fun shareApp(context: Context, key: AppKey, label: String) {
        val text = "$label : https://play.google.com/store/apps/details?id=${key.packageName}"
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        safeStart(context, Intent.createChooser(send, "Partager l'app").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun webSearch(context: Context, query: String, engine: String) {
        val url = when (engine) {
            "duckduckgo" -> "https://duckduckgo.com/?q="
            "qwant" -> "https://www.qwant.com/?q="
            "ecosia" -> "https://www.ecosia.org/search?q="
            "bing" -> "https://www.bing.com/search?q="
            else -> "https://www.google.com/search?q="
        } + Uri.encode(query)
        safeStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Zone « Demander » : transmet la requête à l'assistant par défaut du téléphone. */
    fun ask(context: Context, query: String) {
        val assist = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (query.isNotBlank() && safeStart(context, assist, toast = false)) return
        val voice = Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (safeStart(context, voice, toast = false)) return
        safeStart(context, Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openSettingsPanel(context: Context, action: String) {
        safeStart(context, Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun sendPendingIntent(context: Context, pi: PendingIntent?, fill: Intent? = null) {
        if (pi == null) return
        runCatching {
            val opts = ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= 34) {
                @Suppress("DEPRECATION")
                opts.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }
            pi.send(context, 0, fill, null, null, null, opts.toBundle())
        }
    }

    /** Ouvre le volet de notifications d'Android (option désactivée par défaut). */
    @Suppress("WrongConstant")
    fun expandSystemShade(context: Context) {
        runCatching {
            val sb = context.getSystemService("statusbar")
            sb.javaClass.getMethod("expandNotificationsPanel").invoke(sb)
        }
    }

    fun safeStart(context: Context, intent: Intent, toast: Boolean = true): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        if (toast) Toast.makeText(context, "Aucune app ne peut ouvrir ceci", Toast.LENGTH_SHORT).show()
        false
    } catch (e: SecurityException) {
        false
    }

    fun openAppSettings(context: Context, action: String = Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
        safeStart(context, Intent(action, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
