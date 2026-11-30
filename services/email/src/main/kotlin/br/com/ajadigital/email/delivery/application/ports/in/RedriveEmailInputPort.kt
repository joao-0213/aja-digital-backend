package br.com.ajadigital.email.delivery.application.ports.`in`

import br.com.ajadigital.email.delivery.application.models.RedriveResult

fun interface RedriveEmailInputPort {
    fun redrive(eventId: String): RedriveResult
}
