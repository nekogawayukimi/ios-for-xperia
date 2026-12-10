package fr.librexperia.messages.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.librexperia.data.CommonKeys
import fr.librexperia.design.ThemeMode
import fr.librexperia.messages.transport.RoutingPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.messagesStore by preferencesDataStore(name = "messages_settings")

enum class ListFilter { All, Known, Unknown, Unread }

data class MessagesPrefs(
    val themeMode: ThemeMode = ThemeMode.Dark,
    val pinned: Set<Long> = emptySet(),
    /** -1 = SIM par défaut d'Android. */
    val defaultSubId: Int = -1,
    /** SIM choisie par conversation. */
    val threadSubIds: Map<Long, Int> = emptyMap(),
    val deliveryReports: Boolean = true,
    val autoCopyCodes: Boolean = true,
    val groupAsMms: Boolean = true,
    val longAsMms: Boolean = false,
    val filter: ListFilter = ListFilter.All,
    val notificationPreview: Boolean = true,
) {
    val routing: RoutingPolicy get() = RoutingPolicy(groupAsMms = groupAsMms, maxSmsSegments = if (longAsMms) 3 else 0)
    fun subIdFor(threadId: Long?): Int = threadId?.let { threadSubIds[it] } ?: defaultSubId
}

class MessagesSettings(private val context: Context) {
    private object K {
        val PINNED = stringSetPreferencesKey("pinned")
        val SUB = intPreferencesKey("default_sub")
        val THREAD_SUBS = stringSetPreferencesKey("thread_subs")
        val DELIVERY = booleanPreferencesKey("delivery_reports")
        val COPY = booleanPreferencesKey("auto_copy_codes")
        val GROUP = booleanPreferencesKey("group_mms")
        val LONG = booleanPreferencesKey("long_mms")
        val FILTER = stringPreferencesKey("filter")
        val PREVIEW = booleanPreferencesKey("notification_preview")
    }

    val prefs: Flow<MessagesPrefs> = context.messagesStore.data.map { p -> read(p) }

    private fun read(p: Preferences) = MessagesPrefs(
        themeMode = p[CommonKeys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.Dark,
        pinned = p[K.PINNED].orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
        defaultSubId = p[K.SUB] ?: -1,
        threadSubIds = p[K.THREAD_SUBS].orEmpty().mapNotNull {
            val (t, s) = it.split(':').takeIf { l -> l.size == 2 } ?: return@mapNotNull null
            (t.toLongOrNull() ?: return@mapNotNull null) to (s.toIntOrNull() ?: return@mapNotNull null)
        }.toMap(),
        deliveryReports = p[K.DELIVERY] ?: true,
        autoCopyCodes = p[K.COPY] ?: true,
        groupAsMms = p[K.GROUP] ?: true,
        longAsMms = p[K.LONG] ?: false,
        filter = p[K.FILTER]?.let { runCatching { ListFilter.valueOf(it) }.getOrNull() } ?: ListFilter.All,
        notificationPreview = p[K.PREVIEW] ?: true,
    )

    suspend fun setThemeMode(mode: ThemeMode) = context.messagesStore.edit { it[CommonKeys.THEME_MODE] = mode.name }

    suspend fun setPinned(threadId: Long, pinned: Boolean) = context.messagesStore.edit {
        val cur = it[K.PINNED].orEmpty()
        it[K.PINNED] = if (pinned) cur + threadId.toString() else cur - threadId.toString()
    }

    suspend fun unpinAll(threadIds: Collection<Long>) = context.messagesStore.edit {
        it[K.PINNED] = it[K.PINNED].orEmpty() - threadIds.map(Long::toString).toSet()
    }

    suspend fun setDefaultSubId(subId: Int) = context.messagesStore.edit { it[K.SUB] = subId }

    suspend fun setThreadSubId(threadId: Long, subId: Int) = context.messagesStore.edit {
        val cur = it[K.THREAD_SUBS].orEmpty().filterNot { e -> e.startsWith("$threadId:") }
        it[K.THREAD_SUBS] = (cur + "$threadId:$subId").toSet()
    }

    suspend fun setDeliveryReports(v: Boolean) = context.messagesStore.edit { it[K.DELIVERY] = v }
    suspend fun setAutoCopyCodes(v: Boolean) = context.messagesStore.edit { it[K.COPY] = v }
    suspend fun setGroupAsMms(v: Boolean) = context.messagesStore.edit { it[K.GROUP] = v }
    suspend fun setLongAsMms(v: Boolean) = context.messagesStore.edit { it[K.LONG] = v }
    suspend fun setFilter(v: ListFilter) = context.messagesStore.edit { it[K.FILTER] = v.name }
    suspend fun setNotificationPreview(v: Boolean) = context.messagesStore.edit { it[K.PREVIEW] = v }
}
