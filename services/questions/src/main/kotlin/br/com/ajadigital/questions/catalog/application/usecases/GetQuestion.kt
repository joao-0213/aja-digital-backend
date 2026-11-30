package br.com.ajadigital.questions.catalog.application.usecases

import br.com.ajadigital.questions.catalog.application.ports.`in`.GetQuestionInputPort
import br.com.ajadigital.questions.catalog.application.ports.out.CoreSessionIntrospection
import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.domain.models.Question

class GetQuestion(
    private val catalog: QuestionCatalog,
    private val sessions: CoreSessionIntrospection,
) : GetQuestionInputPort {
    private val validId = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")

    override fun execute(cookie: String?, id: String, hasUnexpectedQuery: Boolean): Question {
        sessions.requireActiveSession(cookie)
        if (hasUnexpectedQuery || !validId.matches(id)) throw InvalidQuestionRequest()
        return catalog.findAvailable(id) ?: throw QuestionNotFound()
    }
}
