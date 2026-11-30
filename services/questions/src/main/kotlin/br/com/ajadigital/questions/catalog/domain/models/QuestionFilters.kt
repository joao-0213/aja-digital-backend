package br.com.ajadigital.questions.catalog.domain.models

data class QuestionFilters(
    val q: String? = null,
    val subject: String? = null,
    val topic: String? = null,
    val difficulty: String? = null,
    val institution: String? = null,
    val year: Int? = null,
)
