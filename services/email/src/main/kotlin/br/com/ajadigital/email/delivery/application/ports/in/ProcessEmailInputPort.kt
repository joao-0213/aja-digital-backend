package br.com.ajadigital.email.delivery.application.ports.`in`

import br.com.ajadigital.email.delivery.application.models.AnnouncementEmail
import br.com.ajadigital.email.delivery.application.models.IdentityEmail
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryOutcome

interface ProcessEmailInputPort {
    fun process(email: IdentityEmail): DeliveryOutcome

    fun processAnnouncement(email: AnnouncementEmail): DeliveryOutcome

    fun recordPoison(eventId: String, eventType: String)
}
