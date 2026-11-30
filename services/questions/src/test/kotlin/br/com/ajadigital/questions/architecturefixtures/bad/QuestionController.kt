package br.com.ajadigital.questions.architecturefixtures.bad

import br.com.ajadigital.questions.catalog.application.ports.`in`.ListQuestionsInputPort
import br.com.ajadigital.questions.catalog.application.ports.`in`.ListQuestionsQuery
import br.com.ajadigital.questions.catalog.application.usecases.ReadQuestionCatalog

class QuestionController(
    private val inputPort: ListQuestionsInputPort,
    private val reader: ReadQuestionCatalog,
) {
    fun list() {
        inputPort.execute(null, ListQuestionsQuery(null, null, null, null, null, null, null, null, null, emptySet()))
        reader.get("q1")
    }
}
