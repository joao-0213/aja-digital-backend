package br.com.ajadigital.email

import br.com.ajadigital.email.delivery.application.ports.out.DeliveryAttempt
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.ports.out.RedriveClaim

internal class InMemoryEmailDeliveryStore : EmailDeliveryStore {
    private data class Row(var status: String, var attempts: Int = 0)

    private val rows = mutableMapOf<String, Row>()

    override fun begin(eventId: String, eventType: String): DeliveryAttempt {
        val row = rows.getOrPut(eventId) { Row("pending") }
        return when (row.status) {
            "sent", "unknown" -> DeliveryAttempt.Acknowledge
            "dead" -> DeliveryAttempt.Dead
            "sending" -> {
                row.status = "unknown"
                DeliveryAttempt.Interrupted
            }
            else -> {
                row.status = "sending"
                DeliveryAttempt.Send(++row.attempts)
            }
        }
    }

    override fun setStatus(eventId: String, status: String, error: String?) {
        rows.getValue(eventId).status = status
    }

    override fun recordPoison(eventId: String, eventType: String) {
        rows.putIfAbsent(eventId, Row("dead"))
    }

    override fun claimRedrive(eventId: String) = RedriveClaim.NOT_ELIGIBLE
    override fun finishRedrive(eventId: String) = Unit
    override fun releaseRedrive(eventId: String) = Unit
}
