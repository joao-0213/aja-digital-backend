package br.com.ajadigital.questions.catalog.application.ports.`in`

import br.com.ajadigital.questions.catalog.application.models.PracticeQuestionCommand
import br.com.ajadigital.questions.catalog.application.models.PracticeQuestionResult

interface PracticeQuestionInputPort {
    fun execute(command: PracticeQuestionCommand): PracticeQuestionResult
}
