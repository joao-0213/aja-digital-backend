package br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses

data class QuestionPracticePage(
    val items: List<QuestionPractice>,
    val page: Int,
    val pageSize: Int,
    val total: Long,
)
