package br.com.ajadigital.questions.catalog.application.ports.`in`

import br.com.ajadigital.questions.catalog.domain.models.QuestionPage

interface ListQuestionsInputPort {
    fun execute(cookie: String?, query: ListQuestionsQuery): QuestionPage
}

data class ListQuestionsQuery(
    val page: String?,
    val pageSize: String?,
    val sort: String?,
    val q: String?,
    val subject: String?,
    val topic: String?,
    val difficulty: String?,
    val institution: String?,
    val year: String?,
    val unexpectedParameters: Set<String>,
)
