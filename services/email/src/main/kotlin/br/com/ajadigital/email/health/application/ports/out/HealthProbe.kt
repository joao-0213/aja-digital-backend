package br.com.ajadigital.email.health.application.ports.out

fun interface HealthProbe {
    fun dependenciesAvailable(): Boolean
}
