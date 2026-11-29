package br.com.ajadigital.email.delivery.application.usecases

import br.com.ajadigital.email.delivery.application.models.RedriveResult
import br.com.ajadigital.email.delivery.application.ports.`in`.RedriveEmailInputPort
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeadLetterQueue
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.ports.out.RedriveClaim

class RedriveDeadEmail(
    private val store: EmailDeliveryStore,
    private val deadLetterQueue: EmailDeadLetterQueue,
) : RedriveEmailInputPort {
    override fun redrive(eventId: String): RedriveResult = when (store.claimRedrive(eventId)) {
        RedriveClaim.IN_PROGRESS -> RedriveResult.IN_PROGRESS
        RedriveClaim.NOT_ELIGIBLE -> RedriveResult.NOT_ELIGIBLE
        RedriveClaim.CLAIMED ->
            try {
                if (deadLetterQueue.republish(eventId)) {
                    store.finishRedrive(eventId)
                    RedriveResult.ACCEPTED
                } else {
                    store.releaseRedrive(eventId)
                    RedriveResult.NOT_ELIGIBLE
                }
            } catch (failure: Exception) {
                store.releaseRedrive(eventId)
                throw failure
            }
    }
}
