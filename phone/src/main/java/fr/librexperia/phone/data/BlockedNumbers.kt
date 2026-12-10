package fr.librexperia.phone.data

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Numéros bloqués un par un : liste de blocage d'Android (accessible à l'app d'appel
 * par défaut), partagée avec l'app SMS et appliquée par le système avant le filtre.
 */
class BlockedNumbersRepository(private val context: Context) {
    fun available(): Boolean = runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(context) }.getOrDefault(false)

    data class Blocked(val id: Long, val number: String)

    suspend fun list(): List<Blocked> = withContext(Dispatchers.IO) {
        if (!available()) return@withContext emptyList()
        runCatching {
            context.contentResolver.query(
                BlockedNumbers.CONTENT_URI,
                arrayOf(BlockedNumbers.COLUMN_ID, BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                null, null, null,
            )?.use { c ->
                buildList { while (c.moveToNext()) add(Blocked(c.getLong(0), c.getString(1) ?: "")) }
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun block(number: String): Boolean = withContext(Dispatchers.IO) {
        if (!available() || number.isBlank()) return@withContext false
        runCatching {
            if (BlockedNumberContract.isBlocked(context, number)) return@runCatching true
            context.contentResolver.insert(
                BlockedNumbers.CONTENT_URI,
                ContentValues().apply { put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) },
            ) != null
        }.getOrDefault(false)
    }

    suspend fun unblock(number: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { BlockedNumberContract.unblock(context, number) > 0 }.getOrDefault(false)
    }

    suspend fun isBlocked(number: String): Boolean = withContext(Dispatchers.IO) {
        available() && runCatching { BlockedNumberContract.isBlocked(context, number) }.getOrDefault(false)
    }
}
