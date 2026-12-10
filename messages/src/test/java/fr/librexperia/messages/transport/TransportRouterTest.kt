package fr.librexperia.messages.transport

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportRouterTest {
    private class Fake(
        override val kind: TransportKind,
        private val available: Boolean = true,
        private val accepts: (OutgoingMessage, RoutingPolicy) -> Boolean,
    ) : MessageTransport {
        var sent = 0
        override fun isAvailable() = available
        override fun supports(message: OutgoingMessage, policy: RoutingPolicy) = accepts(message, policy)
        override suspend fun send(message: OutgoingMessage): SendResult { sent++; return SendResult.Queued(kind, null) }
    }

    private fun router(rcsAvailable: Boolean = false, policy: RoutingPolicy = RoutingPolicy()): Triple<TransportRouter, Fake, Fake> {
        val rcs = Fake(TransportKind.Rcs, rcsAvailable) { _, _ -> true }
        val sms = Fake(TransportKind.Sms) { m, p -> !RoutingRules.needsMms(m, p, (m.text.length + 159) / 160) }
        val mms = Fake(TransportKind.Mms) { _, _ -> true }
        return Triple(TransportRouter(listOf(rcs, sms, mms)) { policy }, sms, mms)
    }

    private val image = OutgoingAttachment("content://x/1", "image/jpeg", 1000)

    @Test
    fun plainTextGoesBySms() {
        val (r, _, _) = router()
        assertEquals(TransportKind.Sms, r.preview(OutgoingMessage(listOf("0611111111"), "Salut")))
    }

    @Test
    fun attachmentsGoByMms() {
        val (r, _, _) = router()
        assertEquals(TransportKind.Mms, r.preview(OutgoingMessage(listOf("0611111111"), "", listOf(image))))
    }

    @Test
    fun groupFollowsPolicy() {
        val group = OutgoingMessage(listOf("0611111111", "0622222222"), "Salut")
        assertEquals(TransportKind.Mms, router().first.preview(group))
        assertEquals(TransportKind.Sms, router(policy = RoutingPolicy(groupAsMms = false)).first.preview(group))
    }

    @Test
    fun longTextSwitchesToMmsOnlyWhenAsked() {
        val long = OutgoingMessage(listOf("0611111111"), "a".repeat(1000))
        assertEquals(TransportKind.Sms, router().first.preview(long))
        assertEquals(TransportKind.Mms, router(policy = RoutingPolicy(maxSmsSegments = 3)).first.preview(long))
    }

    @Test
    fun rcsWinsWhenAvailable() {
        val (r, _, _) = router(rcsAvailable = true)
        assertEquals(TransportKind.Rcs, r.preview(OutgoingMessage(listOf("0611111111"), "Salut", listOf(image))))
    }

    @Test
    fun emptyMessagesAreRejected() = runBlocking {
        val (r, sms, mms) = router()
        assertTrue(r.send(OutgoingMessage(listOf("0611111111"), "  ")) is SendResult.Failed)
        assertTrue(r.send(OutgoingMessage(emptyList(), "Salut")) is SendResult.Failed)
        assertEquals(0, sms.sent + mms.sent)
    }

    @Test
    fun rcsStubIsNeverChosen() {
        val stub = RcsTransport()
        assertEquals(false, stub.isAvailable())
    }
}
