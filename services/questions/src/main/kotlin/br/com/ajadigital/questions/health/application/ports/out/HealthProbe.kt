package br.com.ajadigital.questions.health.application.ports.out

fun interface HealthProbe {
    fun dependenciesAvailable(): Boolean
}
