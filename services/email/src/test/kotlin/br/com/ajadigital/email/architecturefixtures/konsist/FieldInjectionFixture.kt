package br.com.ajadigital.email.architecturefixtures.konsist

import org.springframework.beans.factory.annotation.Autowired

class FieldInjectionFixture {
    @field:Autowired
    lateinit var dependency: Any
}
