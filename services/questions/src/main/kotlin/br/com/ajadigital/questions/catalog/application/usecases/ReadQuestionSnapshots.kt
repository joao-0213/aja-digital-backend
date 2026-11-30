package br.com.ajadigital.questions.catalog.application.usecases

import br.com.ajadigital.questions.catalog.application.ports.`in`.ReadQuestionSnapshotsInputPort
import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.domain.models.Question
import br.com.ajadigital.questions.catalog.domain.models.QuestionSnapshot
import br.com.ajadigital.questions.catalog.domain.models.toSnapshot

class ReadQuestionSnapshots(
    private val catalog: QuestionCatalog,
) : ReadQuestionSnapshotsInputPort {
    private val validId = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")

    override fun execute(ids: List<String>): List<QuestionSnapshot> {
        if (ids.isEmpty() || ids.size > MAX_SNAPSHOT_IDS) throw InvalidQuestionRequest()
        if (ids.distinct().size != ids.size || ids.any { !validId.matches(it) }) throw InvalidQuestionRequest()
        val questions = catalog.findAvailableBatch(ids).associateBy(Question::id)
        if (questions.size != ids.size) throw QuestionNotFound()
        return ids.map { questions.getValue(it).toSnapshot() }
    }
}

private const val MAX_SNAPSHOT_IDS = 100
