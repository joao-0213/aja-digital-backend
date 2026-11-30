package br.com.ajadigital.questions.catalog.application.usecases

import br.com.ajadigital.questions.catalog.application.models.PracticeQuestionCommand
import br.com.ajadigital.questions.catalog.application.models.PracticeQuestionResult
import br.com.ajadigital.questions.catalog.application.ports.`in`.PracticeQuestionInputPort
import br.com.ajadigital.questions.catalog.application.ports.out.CoreSessionIntrospection
import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.domain.models.Question

class PracticeQuestionUseCase(
    private val catalog: QuestionCatalog,
    private val sessions: CoreSessionIntrospection,
) : PracticeQuestionInputPort {
    override fun execute(command: PracticeQuestionCommand): PracticeQuestionResult {
        sessions.requireActiveSession(command.cookie)
        var question = readQuestion(command.questionId)
        if (command.hasUnexpectedParameters) throw InvalidQuestionRequest()
        val choice = requireChoice(command, question)
        repeat(2) {
            val blocked = sessions.practiceBlocked(command.cookie, command.questionId)
            val current = readQuestion(command.questionId)
            if (current.revision == question.revision) {
                if (blocked) throw QuestionPracticeBlocked()
                return PracticeQuestionResult(
                    command.questionId,
                    choice,
                    current.correctOption,
                    choice == current.correctOption,
                    current.explanation,
                )
            }
            question = current
            requireChoice(command, current)
        }
        throw QuestionCatalogChanged()
    }

    private fun readQuestion(id: String): Question {
        if (!validId.matches(id)) throw InvalidQuestionRequest()
        return catalog.findAvailable(id) ?: throw QuestionNotFound()
    }

    private fun requireChoice(
        command: PracticeQuestionCommand,
        question: Question,
    ): Int {
        if (!command.validChoiceBody) throw InvalidQuestionRequest()
        return command.choice?.takeIf { it in question.options.indices } ?: throw InvalidQuestionRequest()
    }

    private companion object {
        val validId = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")
    }
}
