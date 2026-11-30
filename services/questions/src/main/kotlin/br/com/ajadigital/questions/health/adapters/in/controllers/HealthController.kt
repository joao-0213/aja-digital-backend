package br.com.ajadigital.questions.health.adapters.`in`.controllers

import br.com.ajadigital.questions.health.application.ports.`in`.CheckServiceHealthInputPort
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class HealthController(
    private val checkServiceHealth: CheckServiceHealthInputPort,
    @Value("\${app.version:1}") private val version: String,
) {
    @GetMapping("/api/v1/health")
    fun health(): ResponseEntity<Any> = if (checkServiceHealth.check().available) {
        ResponseEntity.ok(mapOf("status" to "ok", "version" to version))
    } else {
        ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(
            mapOf(
                "error" to
                    mapOf(
                        "code" to "API_UNAVAILABLE",
                        "message" to "Service dependencies are unavailable",
                        "requestId" to UUID.randomUUID().toString(),
                    ),
            ),
        )
    }
}
