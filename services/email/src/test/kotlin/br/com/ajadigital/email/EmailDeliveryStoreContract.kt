package br.com.ajadigital.email

import br.com.ajadigital.email.delivery.application.ports.out.DeliveryAttempt
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import org.junit.jupiter.api.Assertions.assertEquals
import java.util.UUID

internal object EmailDeliveryStoreContract {
    fun verify(store: EmailDeliveryStore) {
        val attemptsId = UUID.randomUUID().toString()
        assertEquals(DeliveryAttempt.Send(1), store.begin(attemptsId, EVENT_TYPE))
        store.setStatus(attemptsId, "retry", null)
        assertEquals(DeliveryAttempt.Send(2), store.begin(attemptsId, EVENT_TYPE))
        store.setStatus(attemptsId, "sent", null)
        assertEquals(DeliveryAttempt.Acknowledge, store.begin(attemptsId, EVENT_TYPE))

        val interruptedId = UUID.randomUUID().toString()
        assertEquals(DeliveryAttempt.Send(1), store.begin(interruptedId, EVENT_TYPE))
        assertEquals(DeliveryAttempt.Interrupted, store.begin(interruptedId, EVENT_TYPE))
        assertEquals(DeliveryAttempt.Acknowledge, store.begin(interruptedId, EVENT_TYPE))

        val poisonId = UUID.randomUUID().toString()
        store.recordPoison(poisonId, EVENT_TYPE)
        assertEquals(DeliveryAttempt.Dead, store.begin(poisonId, EVENT_TYPE))

        val duplicatePoisonId = UUID.randomUUID().toString()
        assertEquals(DeliveryAttempt.Send(1), store.begin(duplicatePoisonId, EVENT_TYPE))
        store.setStatus(duplicatePoisonId, "sent", null)
        store.recordPoison(duplicatePoisonId, EVENT_TYPE)
        assertEquals(DeliveryAttempt.Acknowledge, store.begin(duplicatePoisonId, EVENT_TYPE))
    }

    private const val EVENT_TYPE = "identity.email-confirmation-requested"
}
