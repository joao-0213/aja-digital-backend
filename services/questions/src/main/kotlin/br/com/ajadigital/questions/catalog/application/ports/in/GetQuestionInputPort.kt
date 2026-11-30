package br.com.ajadigital.questions.catalog.application.ports.`in`

import br.com.ajadigital.questions.catalog.domain.models.Question

interface GetQuestionInputPort {
    fun execute(cookie: String?, id: String, hasUnexpectedQuery: Boolean): Question
}
