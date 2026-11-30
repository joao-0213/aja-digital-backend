package br.com.ajadigital.questions.health.application.ports.`in`

import br.com.ajadigital.questions.health.domain.models.ServiceReadiness

fun interface CheckServiceHealthInputPort {
    fun check(): ServiceReadiness
}
