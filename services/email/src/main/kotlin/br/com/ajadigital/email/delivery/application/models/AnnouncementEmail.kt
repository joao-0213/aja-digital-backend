package br.com.ajadigital.email.delivery.application.models

data class AnnouncementEmail(
    val eventId: String,
    val eventType: String,
    val recipient: String,
    val title: String,
    val body: String,
    val announcementId: String = "",
)
