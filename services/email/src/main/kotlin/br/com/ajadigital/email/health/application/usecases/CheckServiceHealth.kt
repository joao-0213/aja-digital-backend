package br.com.ajadigital.email.health.application.usecases

import br.com.ajadigital.email.health.application.ports.`in`.CheckServiceHealthInputPort
import br.com.ajadigital.email.health.application.ports.out.HealthProbe
import br.com.ajadigital.email.health.domain.models.ServiceReadiness

class CheckServiceHealth(
    private val probe: HealthProbe,
) : CheckServiceHealthInputPort {
    override operator fun invoke() = ServiceReadiness(probe.dependenciesAvailable())
}
