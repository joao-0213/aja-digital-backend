package br.com.ajadigital.questions.catalog.application.models

data class PracticeQuestionResult(
    val questionId: String,
    val choice: Int,
    val correct: Int,
    val isCorrect: Boolean,
    val explanation: String,
)
