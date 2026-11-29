package br.com.ajadigital.email.health.application.ports.`in`

import br.com.ajadigital.email.health.domain.models.ServiceReadiness

fun interface CheckServiceHealthInputPort {
    operator fun invoke(): ServiceReadiness
}
