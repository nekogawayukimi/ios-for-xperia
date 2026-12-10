package fr.librexperia.messages.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Brouillons par conversation, gardés quand on quitte le fil (texte seul). */
class Drafts(context: Context) {
    private val prefs = context.getSharedPreferences("drafts", Context.MODE_PRIVATE)
    private val _all = MutableStateFlow(load())
    val all: StateFlow<Map<Long, String>> = _all.asStateFlow()

    private fun load(): Map<Long, String> =
        prefs.all.mapNotNull { (k, v) -> (k.toLongOrNull() ?: return@mapNotNull null) to (v as? String ?: return@mapNotNull null) }.toMap()

    fun get(threadId: Long): String = _all.value[threadId].orEmpty()

    fun set(threadId: Long, text: String) {
        if (text.isBlank()) prefs.edit().remove(threadId.toString()).apply()
        else prefs.edit().putString(threadId.toString(), text).apply()
        _all.value = load()
    }

    fun clear(threadIds: Collection<Long>) {
        val e = prefs.edit()
        threadIds.forEach { e.remove(it.toString()) }
        e.apply()
        _all.value = load()
    }
}
