package br.com.ajadigital.email.delivery.application.models

data class IdentityEmail(
    val eventId: String,
    val eventType: String,
    val recipient: String,
    val token: String,
    val purpose: String,
)
