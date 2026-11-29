package br.com.ajadigital.questions.catalog.application.ports.`in`

import br.com.ajadigital.questions.catalog.domain.models.QuestionSnapshot

interface ReadQuestionSnapshotsInputPort {
    fun execute(ids: List<String>): List<QuestionSnapshot>
}
