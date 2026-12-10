package fr.librexperia.phone.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.librexperia.data.LibreSettings
import fr.librexperia.design.ThemeMode
import fr.librexperia.phone.logic.BlockConfig
import fr.librexperia.phone.logic.BlockRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.phoneDataStore: DataStore<Preferences> by preferencesDataStore(name = "phone_settings")

/** Mode de transfert proposé en premier dans l'écran « Transférer l'appel ». */
enum class TransferMode { Direct, TalkFirst }

/** Instantané des réglages de l'app Téléphone. */
data class PhonePrefs(
    val themeMode: ThemeMode = ThemeMode.Dark,
    val onboardingDone: Boolean = false,
    val quickForwardNumber: String = "",
    val blockArcep: Boolean = true,
    val blockHidden: Boolean = false,
    val blockSms: Boolean = false,
    val rules: List<BlockRule> = emptyList(),
    val ruleCounts: Map<String, Int> = emptyMap(),
    /** Id du compte téléphonique (SIM) par défaut, ou vide pour « Demander ». */
    val defaultSim: String = "",
    val quickReplies: List<String> = DEFAULT_REPLIES,
    val transferMode: TransferMode = TransferMode.Direct,
    val noReplyDelay: Int = 20,
    /** Derniers numéros de renvoi envoyés, par clé « <sim>:<code> » (l'état réel est chez l'opérateur). */
    val forwardTargets: Map<String, String> = emptyMap(),
    val dtmfTones: Boolean = true,
    val callbackReminderMinutes: Int = 60,
    /** Annonce du nom de l'appelant : "off", "headphones" ou "always". */
    val announceCalls: String = "off",
    /** Réponse automatique après N secondes (0 = désactivée). */
    val autoAnswerSeconds: Int = 0,
    /** Appels de numéros inconnus : pas de sonnerie, ils vont sur la messagerie et restent dans Récents. */
    val silenceUnknown: Boolean = false,
    /** Masquer mon numéro sur les appels sortants (préfixe #31#). */
    val hideMyNumber: Boolean = false,
    /** Ligne préférée par numéro (forme nationale → id du compte téléphonique). */
    val preferredSims: Map<String, String> = emptyMap(),
) {
    val blockConfig: BlockConfig get() = BlockConfig(rules, blockArcep, blockHidden, blockSms)

    companion object {
        val DEFAULT_REPLIES = listOf(
            "Je ne peux pas répondre pour le moment.",
            "Je te rappelle dès que possible.",
            "En réunion, je te rappelle plus tard.",
        )
    }
}

class PhoneSettings(private val context: Context) {
    private val store = context.phoneDataStore
    private val common = LibreSettings(context)

    private object K {
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val QUICK_FORWARD = stringPreferencesKey("quick_forward")
        val BLOCK_ARCEP = booleanPreferencesKey("block_arcep")
        val BLOCK_HIDDEN = booleanPreferencesKey("block_hidden")
        val BLOCK_SMS = booleanPreferencesKey("block_sms")
        val RULES = stringPreferencesKey("block_rules")
        val RULE_COUNTS = stringPreferencesKey("rule_counts")
        val DEFAULT_SIM = stringPreferencesKey("default_sim")
        val QUICK_REPLIES = stringPreferencesKey("quick_replies")
        val TRANSFER_MODE = stringPreferencesKey("transfer_mode")
        val NO_REPLY_DELAY = intPreferencesKey("no_reply_delay")
        val FORWARD_TARGETS = stringPreferencesKey("forward_targets")
        val DTMF = booleanPreferencesKey("dtmf_tones")
        val CALLBACK_MIN = intPreferencesKey("callback_minutes")
        val ANNOUNCE = stringPreferencesKey("announce_calls")
        val AUTO_ANSWER = intPreferencesKey("auto_answer_s")
        val SILENCE_UNKNOWN = booleanPreferencesKey("silence_unknown")
        val HIDE_NUMBER = booleanPreferencesKey("hide_my_number")
        val PREFERRED_SIMS = stringPreferencesKey("preferred_sims")
    }

    val prefs: Flow<PhonePrefs> = combine(store.data, common.themeMode) { p, theme ->
        PhonePrefs(
            themeMode = theme,
            onboardingDone = p[K.ONBOARDING] ?: false,
            quickForwardNumber = p[K.QUICK_FORWARD] ?: "",
            blockArcep = p[K.BLOCK_ARCEP] ?: true,
            blockHidden = p[K.BLOCK_HIDDEN] ?: false,
            blockSms = p[K.BLOCK_SMS] ?: false,
            rules = BlockRule.listFromJson(p[K.RULES]),
            ruleCounts = mapFromJson(p[K.RULE_COUNTS]).mapValues { it.value.toIntOrNull() ?: 0 },
            defaultSim = p[K.DEFAULT_SIM] ?: "",
            quickReplies = p[K.QUICK_REPLIES]?.let { listFromJson(it) } ?: PhonePrefs.DEFAULT_REPLIES,
            transferMode = p[K.TRANSFER_MODE]?.let { runCatching { TransferMode.valueOf(it) }.getOrNull() } ?: TransferMode.Direct,
            noReplyDelay = p[K.NO_REPLY_DELAY] ?: 20,
            forwardTargets = mapFromJson(p[K.FORWARD_TARGETS]),
            dtmfTones = p[K.DTMF] ?: true,
            callbackReminderMinutes = p[K.CALLBACK_MIN] ?: 60,
            announceCalls = p[K.ANNOUNCE] ?: "off",
            autoAnswerSeconds = p[K.AUTO_ANSWER] ?: 0,
            silenceUnknown = p[K.SILENCE_UNKNOWN] ?: false,
            hideMyNumber = p[K.HIDE_NUMBER] ?: false,
            preferredSims = mapFromJson(p[K.PREFERRED_SIMS]),
        )
    }

    suspend fun current(): PhonePrefs = prefs.first()

    val blockConfig: Flow<BlockConfig> = prefs.map { it.blockConfig }

    suspend fun setTheme(mode: ThemeMode) = common.setThemeMode(mode)
    suspend fun setOnboardingDone() = store.edit { it[K.ONBOARDING] = true }
    suspend fun setQuickForward(number: String) = store.edit { it[K.QUICK_FORWARD] = number.trim() }
    suspend fun setBlockArcep(v: Boolean) = store.edit { it[K.BLOCK_ARCEP] = v }
    suspend fun setBlockHidden(v: Boolean) = store.edit { it[K.BLOCK_HIDDEN] = v }
    suspend fun setBlockSms(v: Boolean) = store.edit { it[K.BLOCK_SMS] = v }
    suspend fun setDefaultSim(id: String) = store.edit { it[K.DEFAULT_SIM] = id }
    suspend fun setTransferMode(m: TransferMode) = store.edit { it[K.TRANSFER_MODE] = m.name }
    suspend fun setNoReplyDelay(s: Int) = store.edit { it[K.NO_REPLY_DELAY] = s }
    suspend fun setDtmfTones(v: Boolean) = store.edit { it[K.DTMF] = v }
    suspend fun setCallbackMinutes(m: Int) = store.edit { it[K.CALLBACK_MIN] = m }
    suspend fun setAnnounceCalls(v: String) = store.edit { it[K.ANNOUNCE] = v }
    suspend fun setAutoAnswer(s: Int) = store.edit { it[K.AUTO_ANSWER] = s }
    suspend fun setSilenceUnknown(v: Boolean) = store.edit { it[K.SILENCE_UNKNOWN] = v }
    suspend fun setHideMyNumber(v: Boolean) = store.edit { it[K.HIDE_NUMBER] = v }
    suspend fun setPreferredSim(normalizedNumber: String, simId: String?) = store.edit {
        val m = mapFromJson(it[K.PREFERRED_SIMS]).toMutableMap()
        if (simId.isNullOrBlank()) m.remove(normalizedNumber) else m[normalizedNumber] = simId
        it[K.PREFERRED_SIMS] = mapToJson(m)
    }

    suspend fun setQuickReplies(list: List<String>) = store.edit {
        it[K.QUICK_REPLIES] = JSONArray().apply { list.filter { s -> s.isNotBlank() }.forEach { s -> put(s) } }.toString()
    }

    suspend fun saveRule(rule: BlockRule) = store.edit {
        val rules = BlockRule.listFromJson(it[K.RULES]).filterNot { r -> r.id == rule.id } + rule
        it[K.RULES] = BlockRule.listToJson(rules)
    }

    suspend fun deleteRule(id: String) = store.edit {
        it[K.RULES] = BlockRule.listToJson(BlockRule.listFromJson(it[K.RULES]).filterNot { r -> r.id == id })
    }

    suspend fun incrementRuleCount(id: String) = store.edit {
        val m = mapFromJson(it[K.RULE_COUNTS]).toMutableMap()
        m[id] = ((m[id]?.toIntOrNull() ?: 0) + 1).toString()
        it[K.RULE_COUNTS] = mapToJson(m)
    }

    suspend fun setForwardTarget(key: String, number: String?) = store.edit {
        val m = mapFromJson(it[K.FORWARD_TARGETS]).toMutableMap()
        if (number.isNullOrBlank()) m.remove(key) else m[key] = number
        it[K.FORWARD_TARGETS] = mapToJson(m)
    }

    suspend fun clearForwardTargets(simPrefix: String) = store.edit {
        it[K.FORWARD_TARGETS] = mapToJson(mapFromJson(it[K.FORWARD_TARGETS]).filterKeys { k -> !k.startsWith("$simPrefix:") })
    }

    private fun mapFromJson(s: String?): Map<String, String> {
        if (s.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(s)
            o.keys().asSequence().associateWith { k -> o.optString(k) }
        }.getOrDefault(emptyMap())
    }

    private fun mapToJson(m: Map<String, String>): String = JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }.toString()

    private fun listFromJson(s: String): List<String> = runCatching {
        val a = JSONArray(s)
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(PhonePrefs.DEFAULT_REPLIES)
}
