package br.com.ajadigital.questions.catalog.domain.models

data class QuestionPage(
    val items: List<Question>,
    val page: Int,
    val pageSize: Int,
    val total: Long,
)
