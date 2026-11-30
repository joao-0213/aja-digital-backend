package br.com.ajadigital.email

import br.com.ajadigital.email.delivery.application.models.RedriveResult
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryAttempt
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeadLetterQueue
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.ports.out.RedriveClaim
import br.com.ajadigital.email.delivery.application.usecases.RedriveDeadEmail
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class RedriveDeadEmailTests {
    @Test
    fun `claim precedes republish and confirmed message finishes claim`() {
        val events = mutableListOf<String>()
        val store = RecordingStore(events, RedriveClaim.CLAIMED)
        val queue = queue(events) { events += "republish"; true }

        assertEquals(RedriveResult.ACCEPTED, RedriveDeadEmail(store, queue).redrive("event-1"))
        assertEquals(listOf("claim", "republish", "finish"), events)
    }

    @Test
    fun `missing message releases claim`() {
        val events = mutableListOf<String>()
        val store = RecordingStore(events, RedriveClaim.CLAIMED)
        val queue = queue(events) { events += "republish"; false }

        assertEquals(RedriveResult.NOT_ELIGIBLE, RedriveDeadEmail(store, queue).redrive("event-1"))
        assertEquals(listOf("claim", "republish", "release"), events)
    }

    @Test
    fun `republish exception releases claim and propagates`() {
        val events = mutableListOf<String>()
        val store = RecordingStore(events, RedriveClaim.CLAIMED)
        val queue = queue(events) { events += "republish"; error("broker failed") }

        assertThrows(IllegalStateException::class.java) { RedriveDeadEmail(store, queue).redrive("event-1") }
        assertEquals(listOf("claim", "republish", "release"), events)
    }

    @Test
    fun `in-progress and ineligible claims do not republish`() {
        listOf(RedriveClaim.IN_PROGRESS to RedriveResult.IN_PROGRESS, RedriveClaim.NOT_ELIGIBLE to RedriveResult.NOT_ELIGIBLE)
            .forEach { (claim, result) ->
                val events = mutableListOf<String>()
                val useCase = RedriveDeadEmail(RecordingStore(events, claim), queue(events) { events += "republish"; true })

                assertEquals(result, useCase.redrive("event-1"))
                assertEquals(listOf("claim"), events)
            }
    }

    private class RecordingStore(
        private val events: MutableList<String>,
        private val claim: RedriveClaim,
    ) : EmailDeliveryStore {
        override fun begin(eventId: String, eventType: String): DeliveryAttempt = error("unused")
        override fun setStatus(eventId: String, status: String, error: String?) = error("unused")
        override fun recordPoison(eventId: String, eventType: String) = error("unused")
        override fun claimRedrive(eventId: String): RedriveClaim { events += "claim"; return claim }
        override fun finishRedrive(eventId: String) { events += "finish" }
        override fun releaseRedrive(eventId: String) { events += "release" }
    }

    private fun queue(
        events: MutableList<String>,
        republish: (String) -> Boolean,
    ) = object : EmailDeadLetterQueue {
        override fun republish(eventId: String): Boolean = republish(eventId)
    }
}
