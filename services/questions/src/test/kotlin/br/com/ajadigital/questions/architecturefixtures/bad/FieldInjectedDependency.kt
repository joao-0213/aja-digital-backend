package br.com.ajadigital.questions.architecturefixtures.bad

import org.springframework.beans.factory.annotation.Autowired

class FieldInjectedDependency {
    @field:Autowired
    lateinit var dependency: Any
}
