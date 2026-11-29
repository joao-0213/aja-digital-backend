package br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses

import br.com.ajadigital.questions.catalog.domain.models.QuestionSnapshot

data class QuestionSnapshotsResponse(
    val snapshots: List<QuestionSnapshot>,
)
