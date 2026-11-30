package br.com.ajadigital.questions.catalog.adapters.`in`.controllers.bad

import br.com.ajadigital.questions.catalog.application.ports.out.CoreSessionIntrospection
import br.com.ajadigital.questions.catalog.application.usecases.ReadQuestionCatalog
import org.springframework.web.bind.annotation.RestController

@RestController
class PracticeBoundaryController(
    private val sessions: CoreSessionIntrospection,
    private val catalog: ReadQuestionCatalog,
)
