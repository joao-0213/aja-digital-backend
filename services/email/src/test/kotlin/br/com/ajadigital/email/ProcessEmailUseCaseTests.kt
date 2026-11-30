package br.com.ajadigital.email

import br.com.ajadigital.email.delivery.application.models.IdentityEmail
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryAttempt
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryFailure
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryOutcome
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.ports.out.EmailSender
import br.com.ajadigital.email.delivery.application.ports.out.RedriveClaim
import br.com.ajadigital.email.delivery.application.usecases.ProcessEmailUseCase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ProcessEmailUseCaseTests {
    @Test
    fun `successful delivery claims calls provider then records sent`() {
        assertDelivery(DeliveryAttempt.Send(1), expectedOutcome = DeliveryOutcome.ACKNOWLEDGED) { calls ->
            assertEquals(listOf("claim", "provider", "status:sent"), calls)
        }
    }

    @Test
    fun `retryable failure records retry and returns retry`() {
        assertDelivery(DeliveryAttempt.Send(1), DeliveryFailure(ambiguous = false), DeliveryOutcome.RETRY) { calls ->
            assertEquals(listOf("claim", "provider", "status:retry"), calls)
        }
    }

    @Test
    fun `fifth failure records dead and returns dead`() {
        assertDelivery(DeliveryAttempt.Send(5), DeliveryFailure(ambiguous = false), DeliveryOutcome.DEAD) { calls ->
            assertEquals(listOf("claim", "provider", "status:dead"), calls)
        }
    }

    @Test
    fun `ambiguous failure records unknown and acknowledges`() {
        assertDelivery(DeliveryAttempt.Send(1), DeliveryFailure(ambiguous = true), DeliveryOutcome.ACKNOWLEDGED) { calls ->
            assertEquals(listOf("claim", "provider", "status:unknown"), calls)
        }
    }

    @Test
    fun `duplicate delivery is acknowledged without provider call`() {
        assertDelivery(DeliveryAttempt.Acknowledge, expectedOutcome = DeliveryOutcome.ACKNOWLEDGED) { calls ->
            assertEquals(listOf("claim"), calls)
        }
    }

    private fun assertDelivery(
        attempt: DeliveryAttempt,
        failure: DeliveryFailure? = null,
        expectedOutcome: DeliveryOutcome,
        verifyCalls: (List<String>) -> Unit,
    ) {
        val calls = mutableListOf<String>()
        val store = object : EmailDeliveryStore {
            override fun begin(eventId: String, eventType: String): DeliveryAttempt {
                calls += "claim"
                return attempt
            }

            override fun setStatus(eventId: String, status: String, error: String?) {
                calls += "status:$status"
            }

            override fun recordPoison(eventId: String, eventType: String) = Unit
            override fun claimRedrive(eventId: String) = RedriveClaim.NOT_ELIGIBLE
            override fun finishRedrive(eventId: String) = Unit
            override fun releaseRedrive(eventId: String) = Unit
        }
        val sender = object : EmailSender {
            override fun send(eventId: String, recipient: String, token: String, purpose: String) {
                calls += "provider"
                failure?.let { throw it }
            }
        }

        assertEquals(expectedOutcome, ProcessEmailUseCase(store, sender).process(email))
        verifyCalls(calls)
    }

    private companion object {
        val email = IdentityEmail("event-1", "identity.email-confirmation-requested", "worker@example.test", "token", "email_confirmation")
    }
}
