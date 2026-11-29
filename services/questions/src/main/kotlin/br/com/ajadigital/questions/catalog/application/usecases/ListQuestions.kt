package br.com.ajadigital.questions.catalog.application.usecases

import br.com.ajadigital.questions.catalog.application.ports.`in`.ListQuestionsInputPort
import br.com.ajadigital.questions.catalog.application.ports.`in`.ListQuestionsQuery
import br.com.ajadigital.questions.catalog.application.ports.out.CoreSessionIntrospection
import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.domain.models.QuestionFilters
import br.com.ajadigital.questions.catalog.domain.models.QuestionPage

class ListQuestions(
    private val catalog: QuestionCatalog,
    private val sessions: CoreSessionIntrospection,
) : ListQuestionsInputPort {
    override fun execute(cookie: String?, query: ListQuestionsQuery): QuestionPage {
        sessions.requireActiveSession(cookie)
        if (query.unexpectedParameters.any { it !in listQueryParameters }) throw InvalidQuestionRequest()
        val page = integer(query.page, 1, 1)
        val pageSize = integer(query.pageSize, 20, 1, 100)
        val year = query.year?.let { integer(it, 0, 0) }
        if (query.difficulty != null && query.difficulty !in difficulties) throw InvalidQuestionRequest()
        val sort = query.sort ?: "id"
        if (sort !in sorts) throw InvalidQuestionRequest()
        return catalog.findPage(
            QuestionFilters(query.q, query.subject, query.topic, query.difficulty, query.institution, year),
            page,
            pageSize,
            sort,
        )
    }

    private fun integer(value: String?, default: Int, minimum: Int, maximum: Int = Int.MAX_VALUE): Int {
        if (value == null) return default
        val parsed = value.toIntOrNull() ?: throw InvalidQuestionRequest()
        if (parsed !in minimum..maximum) throw InvalidQuestionRequest()
        return parsed
    }

    private companion object {
        val listQueryParameters = setOf("page", "pageSize", "sort", "q", "subject", "topic", "difficulty", "institution", "year")
        val difficulties = setOf("easy", "medium", "hard")
        val sorts = setOf("id", "-id", "createdAt", "-createdAt")
    }
}
