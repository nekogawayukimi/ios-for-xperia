package fr.librexperia.launcher.settings

import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import fr.librexperia.launcher.notifications.NotificationRepository

/** État des accès spéciaux demandés par le launcher. */
object Permissions {
    fun isDefaultHome(context: Context): Boolean =
        context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true

    fun homeRoleIntent(context: Context): Intent? {
        val rm = context.getSystemService(RoleManager::class.java) ?: return null
        return if (rm.isRoleAvailable(RoleManager.ROLE_HOME)) rm.createRequestRoleIntent(RoleManager.ROLE_HOME) else null
    }

    fun hasNotificationAccess(context: Context) = NotificationRepository.hasAccess(context)

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun canDrawOverlays(context: Context) = Settings.canDrawOverlays(context)

    fun ignoresBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    fun appDetails(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    fun notificationAccess() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    fun overlay(context: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    @android.annotation.SuppressLint("BatteryLife")
    fun batteryOptimization(context: Context) =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))

    /** Nombre d'accès accordés parmi les 4 principaux (pour la ligne « Autorisations »). */
    fun grantedCount(context: Context): Int = listOf(
        isDefaultHome(context), hasNotificationAccess(context), canDrawOverlays(context), ignoresBatteryOptimizations(context),
    ).count { it }
}
