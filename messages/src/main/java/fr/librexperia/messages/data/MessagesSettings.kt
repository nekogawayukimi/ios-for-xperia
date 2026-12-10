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
    /** Conversations dont les alertes sont masquées. */
    val muted: Set<Long> = emptySet(),
    /** Noms donnés aux conversations de groupe (local au téléphone). */
    val groupNames: Map<Long, String> = emptyMap(),
    val showSubject: Boolean = false,
    val showCounter: Boolean = true,
    /** Conservation des messages en jours (0 = toujours). */
    val keepDays: Int = 0,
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
        val MUTED = stringSetPreferencesKey("muted")
        val NAMES = stringSetPreferencesKey("group_names")
        val SUBJECT = booleanPreferencesKey("show_subject")
        val COUNTER = booleanPreferencesKey("show_counter")
        val KEEP = intPreferencesKey("keep_days")
    }

    private val SEP = '\u0001'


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
        muted = p[K.MUTED].orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
        groupNames = p[K.NAMES].orEmpty().mapNotNull {
            val id = it.substringBefore(SEP).toLongOrNull() ?: return@mapNotNull null
            id to it.substringAfter(SEP)
        }.toMap(),
        showSubject = p[K.SUBJECT] ?: false,
        showCounter = p[K.COUNTER] ?: true,
        keepDays = p[K.KEEP] ?: 0,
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
    suspend fun setShowSubject(v: Boolean) = context.messagesStore.edit { it[K.SUBJECT] = v }
    suspend fun setShowCounter(v: Boolean) = context.messagesStore.edit { it[K.COUNTER] = v }
    suspend fun setKeepDays(v: Int) = context.messagesStore.edit { it[K.KEEP] = v }

    suspend fun setMuted(threadId: Long, muted: Boolean) = context.messagesStore.edit {
        val cur = it[K.MUTED].orEmpty()
        it[K.MUTED] = if (muted) cur + threadId.toString() else cur - threadId.toString()
    }

    suspend fun setGroupName(threadId: Long, name: String?) = context.messagesStore.edit {
        val cur = it[K.NAMES].orEmpty().filterNot { e -> e.substringBefore(SEP) == threadId.toString() }
        it[K.NAMES] = if (name.isNullOrBlank()) cur.toSet() else (cur + "$threadId$SEP${name.trim()}").toSet()
    }

    /** Oublie tout ce qui concerne des conversations supprimées. */
    suspend fun forgetThreads(threadIds: Collection<Long>) = context.messagesStore.edit {
        val ids = threadIds.map(Long::toString).toSet()
        it[K.PINNED] = it[K.PINNED].orEmpty() - ids
        it[K.MUTED] = it[K.MUTED].orEmpty() - ids
        it[K.NAMES] = it[K.NAMES].orEmpty().filterNot { e -> e.substringBefore(SEP) in ids }.toSet()
        it[K.THREAD_SUBS] = it[K.THREAD_SUBS].orEmpty().filterNot { e -> e.substringBefore(':') in ids }.toSet()
    }
}
