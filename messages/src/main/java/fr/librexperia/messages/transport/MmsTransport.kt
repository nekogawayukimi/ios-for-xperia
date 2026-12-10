package fr.librexperia.messages.transport

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import fr.librexperia.messages.mms.MmsMessageType
import fr.librexperia.messages.mms.MmsPdu
import fr.librexperia.messages.mms.MmsStore
import fr.librexperia.messages.mms.PduComposer
import fr.librexperia.messages.mms.PduPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.random.Random

/** Envoi en MMS : photos, vidéos courtes, groupes, sujet. */
class MmsTransport(
    private val context: Context,
    private val store: MmsStore,
    private val deliveryReports: () -> Boolean,
) : MessageTransport {
    override val kind = TransportKind.Mms

    override fun isAvailable(): Boolean = true

    override fun supports(message: OutgoingMessage, policy: RoutingPolicy): Boolean = true

    /** Taille maximale d'un MMS chez l'opérateur de cette SIM (300 Ko par défaut). */
    fun maxMessageSize(subId: Int): Int = runCatching {
        Sims.smsManager(context, subId).carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, DEFAULT_MAX)
    }.getOrNull()?.takeIf { it > 0 } ?: DEFAULT_MAX

    override suspend fun send(message: OutgoingMessage): SendResult = withContext(Dispatchers.IO) {
        val subId = Sims.resolve(context, message.subscriptionId)
        val sms = Sims.smsManager(context, subId)
        val cfg = runCatching { sms.carrierConfigValues }.getOrNull()
        val maxSize = maxMessageSize(subId)
        val maxW = (cfg?.getInt(SmsManager.MMS_CONFIG_MAX_IMAGE_WIDTH, 1600) ?: 1600).coerceIn(480, 1600)
        val maxH = (cfg?.getInt(SmsManager.MMS_CONFIG_MAX_IMAGE_HEIGHT, 1600) ?: 1600).coerceIn(480, 1600)

        val textPart = message.text.takeIf { it.isNotBlank() }?.let {
            PduPart("text/plain", it.toByteArray(), name = "text_0.txt", contentId = "text_0", contentLocation = "text_0.txt", charset = 106)
        }
        val budget = (maxSize - (textPart?.data?.size ?: 0) - OVERHEAD) / max(1, message.attachments.size)
        val media = ArrayList<PduPart>()
        message.attachments.forEachIndexed { i, a ->
            val uri = Uri.parse(a.uri)
            val compressible = a.isImage && !a.mimeType.contains("gif")
            val data = if (compressible) compressImage(uri, budget, maxW, maxH) else readLimited(uri, budget)
            if (data == null) {
                val ko = maxSize / 1024
                return@withContext SendResult.Failed(kind, if (a.isVideo) "Vidéo trop lourde pour un MMS ($ko Ko au maximum)" else "Pièce jointe trop lourde pour un MMS ($ko Ko au maximum)")
            }
            val type = if (compressible) "image/jpeg" else a.mimeType
            val ext = if (compressible) "jpg" else extension(type, a.name)
            val base = when { a.isImage -> "image"; a.isVideo -> "video"; type.startsWith("audio/") -> "audio"; else -> "file" } + i
            media += PduPart(type, data, name = "$base.$ext", contentId = base, contentLocation = "$base.$ext")
        }
        val smil = PduComposer.smil(media, textPart)
        val parts = listOf(smil) + media + listOfNotNull(textPart)
        val threadId = message.threadId ?: Telephony.Threads.getOrCreateThreadId(context, message.recipients.toSet())
        val tid = "T" + java.lang.Long.toHexString(System.currentTimeMillis()) + Random.nextInt(0x10000).toString(16)
        val now = System.currentTimeMillis() / 1000L
        val report = deliveryReports()
        val record = MmsPdu(
            messageType = MmsMessageType.SEND_REQ, transactionId = tid, to = message.recipients, subject = message.subject,
            date = now, contentType = "application/vnd.wap.multipart.related", parts = parts, deliveryReport = report,
        )
        val uri = store.insertMessage(record, Telephony.Mms.MESSAGE_BOX_OUTBOX, threadId, subId, message.recipients, null, read = true)
            ?: return@withContext SendResult.Failed(kind, "Impossible d'enregistrer le MMS")
        val bytes = PduComposer.sendRequest(tid, message.recipients, parts, message.subject, now, report)
        val ok = transmit(uri, bytes, subId)
        if (!ok) SendResult.Failed(kind, "Le service MMS a refusé l'envoi") else SendResult.Queued(kind, uri.toString())
    }

    /** Confie une PDU au service MMS du système ; le résultat arrive dans [SendStatusReceiver]. */
    fun transmit(messageUri: Uri, pdu: ByteArray, subId: Int): Boolean {
        val file = store.pduFile("send-${messageUri.lastPathSegment}-${System.currentTimeMillis()}.pdu")
        file.writeBytes(pdu)
        val intent = Intent(SendStatusReceiver.ACTION_MMS_SENT, messageUri, context, SendStatusReceiver::class.java)
            .putExtra(SendStatusReceiver.EXTRA_FILE, file.path)
        val code = (messageUri.lastPathSegment?.toIntOrNull() ?: 0) * 2 + 1_000_000
        val pi = PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return try {
            Sims.smsManager(context, subId).sendMultimediaMessage(context, store.shareUri(file), null, null, pi)
            true
        } catch (e: Exception) {
            store.moveToBox(messageUri, Telephony.Mms.MESSAGE_BOX_FAILED)
            file.delete()
            false
        }
    }

    private fun readLimited(uri: Uri, limit: Int): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > limit) return@runCatching null
            }
            out.toByteArray()
        }
    }.getOrNull()

    /** Réduit et recompresse une photo pour qu'elle tienne dans [budget] octets. */
    private fun compressImage(uri: Uri, budget: Int, maxW: Int, maxH: Int): ByteArray? = runCatching {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxW || bounds.outHeight / (sample * 2) >= maxH) sample *= 2
        var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: return@runCatching null
        val rotation = cr.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        bmp = fit(bmp, maxW, maxH, rotation)
        repeat(5) {
            var q = 85
            while (q >= 35) {
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
                if (out.size() <= budget) return@runCatching out.toByteArray()
                q -= 12
            }
            bmp = Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * 0.75f).toInt()), max(1, (bmp.height * 0.75f).toInt()), true)
        }
        null
    }.getOrNull()

    private fun fit(src: Bitmap, maxW: Int, maxH: Int, rotation: Float): Bitmap {
        val scale = minOf(1f, maxW.toFloat() / src.width, maxH.toFloat() / src.height).let {
            if (rotation == 90f || rotation == 270f) minOf(1f, maxW.toFloat() / src.height, maxH.toFloat() / src.width) else it
        }
        if (scale >= 1f && rotation == 0f) return src
        val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun extension(mime: String, name: String?): String {
        name?.substringAfterLast('.', "")?.takeIf { it.length in 2..4 }?.let { return it.lowercase() }
        return when (mime) {
            "video/3gpp" -> "3gp"
            "video/mp4" -> "mp4"
            "image/png" -> "png"
            "image/gif" -> "gif"
            "audio/amr" -> "amr"
            "audio/mpeg" -> "mp3"
            "text/x-vcard", "text/vcard" -> "vcf"
            else -> mime.substringAfter('/').take(4)
        }
    }

    companion object {
        const val DEFAULT_MAX = 300 * 1024
        private const val OVERHEAD = 6 * 1024
    }
}
