package br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses

data class QuestionPractice(
    val id: String,
    val subject: String,
    val topic: String,
    val difficulty: String,
    val institution: String,
    val year: Int,
    val statement: String,
    val options: List<String>,
    val image: QuestionPracticeImage?,
)
