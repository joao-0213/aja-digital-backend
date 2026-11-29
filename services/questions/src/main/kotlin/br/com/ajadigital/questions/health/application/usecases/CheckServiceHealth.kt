package br.com.ajadigital.questions.health.application.usecases

import br.com.ajadigital.questions.health.application.ports.`in`.CheckServiceHealthInputPort
import br.com.ajadigital.questions.health.application.ports.out.HealthProbe
import br.com.ajadigital.questions.health.domain.models.ServiceReadiness

class CheckServiceHealth(
    private val probe: HealthProbe,
) : CheckServiceHealthInputPort {
    override fun check() = ServiceReadiness(probe.dependenciesAvailable())
}
