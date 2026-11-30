package br.com.ajadigital.email.delivery.application.ports.out

interface EmailDeadLetterQueue {
    fun republish(eventId: String): Boolean
}
