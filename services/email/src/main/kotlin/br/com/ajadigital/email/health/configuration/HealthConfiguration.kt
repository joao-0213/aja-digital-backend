package br.com.ajadigital.email.health.configuration

import br.com.ajadigital.email.health.application.ports.`in`.CheckServiceHealthInputPort
import br.com.ajadigital.email.health.application.ports.out.HealthProbe
import br.com.ajadigital.email.health.application.usecases.CheckServiceHealth
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class HealthConfiguration {
    @Bean
    fun checkServiceHealth(probe: HealthProbe): CheckServiceHealthInputPort = CheckServiceHealth(probe)
}
