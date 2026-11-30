package br.com.ajadigital.email.delivery.application.usecases

import br.com.ajadigital.email.delivery.application.models.AnnouncementEmail
import br.com.ajadigital.email.delivery.application.models.IdentityEmail
import br.com.ajadigital.email.delivery.application.ports.`in`.ProcessEmailInputPort
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryAttempt
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryFailure
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryOutcome
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.ports.out.EmailSender

class ProcessEmailUseCase(
    private val store: EmailDeliveryStore,
    private val sender: EmailSender,
) : ProcessEmailInputPort {
    override fun process(email: IdentityEmail): DeliveryOutcome = process(email.eventId, email.eventType) {
        sender.send(email.eventId, email.recipient, email.token, email.purpose)
    }

    override fun processAnnouncement(email: AnnouncementEmail): DeliveryOutcome = process(email.eventId, email.eventType) {
        sender.sendAnnouncement(email.eventId, email.recipient, email.title, email.body, email.announcementId)
    }

    override fun recordPoison(eventId: String, eventType: String) = store.recordPoison(eventId, eventType)

    // An unclassified provider exception is ambiguous, so record unknown to prevent a resend.
    @Suppress("TooGenericExceptionCaught")
    private fun process(
        eventId: String,
        eventType: String,
        send: () -> Unit,
    ): DeliveryOutcome = when (val attempt = store.begin(eventId, eventType)) {
        DeliveryAttempt.Acknowledge, DeliveryAttempt.Interrupted -> DeliveryOutcome.ACKNOWLEDGED
        DeliveryAttempt.Dead -> DeliveryOutcome.DEAD
        is DeliveryAttempt.Send ->
            try {
                send()
                store.setStatus(eventId, "sent", null)
                DeliveryOutcome.ACKNOWLEDGED
            } catch (failure: DeliveryFailure) {
                when {
                    failure.ambiguous -> {
                        store.setStatus(eventId, "unknown", failure.javaClass.simpleName)
                        DeliveryOutcome.ACKNOWLEDGED
                    }
                    attempt.count >= MAX_ATTEMPTS -> {
                        store.setStatus(eventId, "dead", failure.javaClass.simpleName)
                        DeliveryOutcome.DEAD
                    }
                    else -> {
                        store.setStatus(eventId, "retry", failure.javaClass.simpleName)
                        DeliveryOutcome.RETRY
                    }
                }
            } catch (failure: Exception) {
                store.setStatus(eventId, "unknown", failure.javaClass.simpleName)
                DeliveryOutcome.ACKNOWLEDGED
            }
    }

    companion object {
        private const val MAX_ATTEMPTS = 5
    }
}
