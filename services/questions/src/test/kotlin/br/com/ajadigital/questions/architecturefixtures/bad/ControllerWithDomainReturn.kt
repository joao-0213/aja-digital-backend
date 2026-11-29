package br.com.ajadigital.questions.architecturefixtures.bad

import br.com.ajadigital.questions.catalog.domain.models.Question
import org.springframework.context.annotation.Profile
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@Profile("architecture-fixture")
class ControllerWithDomainReturn {
    @GetMapping("/fixture")
    fun fixture(): Question = error("fixture")
}
