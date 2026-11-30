package br.com.ajadigital.email.architecturefixtures.adapters.`in`.controllers.konsist

import br.com.ajadigital.email.delivery.application.ports.`in`.RedriveEmailInputPort
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class InternalResponseFixture {
    @GetMapping("/fixture")
    fun response(): RedriveEmailInputPort = TODO()
}
