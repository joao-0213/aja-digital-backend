package br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses

data class QuestionPracticeResult(
    val questionId: String,
    val choice: Int,
    val correct: Int,
    val isCorrect: Boolean,
    val explanation: String,
)
