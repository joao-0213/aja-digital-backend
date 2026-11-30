package br.com.ajadigital.questions.catalog.application.models

data class PracticeQuestionCommand(
    val cookie: String?,
    val questionId: String,
    val choice: Int?,
    val validChoiceBody: Boolean,
    val hasUnexpectedParameters: Boolean,
)
