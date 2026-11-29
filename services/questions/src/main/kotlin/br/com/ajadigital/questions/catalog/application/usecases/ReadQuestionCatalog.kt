package br.com.ajadigital.questions.catalog.application.usecases

import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.domain.models.Question

class ReadQuestionCatalog(
    private val catalog: QuestionCatalog,
) {
    private val validId = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")

    fun get(id: String): Question {
        if (!validId.matches(id)) throw InvalidQuestionRequest()
        return catalog.findAvailable(id) ?: throw QuestionNotFound()
    }
}
