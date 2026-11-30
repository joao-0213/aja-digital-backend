package br.com.ajadigital.questions.catalog.application.ports.out

import br.com.ajadigital.questions.catalog.domain.models.Question
import br.com.ajadigital.questions.catalog.domain.models.QuestionFilters
import br.com.ajadigital.questions.catalog.domain.models.QuestionPage

interface QuestionCatalog {
    fun findPage(
        filters: QuestionFilters,
        page: Int,
        pageSize: Int,
        sort: String,
    ): QuestionPage

    fun findAvailable(id: String): Question?

    fun findAvailableBatch(ids: List<String>): List<Question>
}
