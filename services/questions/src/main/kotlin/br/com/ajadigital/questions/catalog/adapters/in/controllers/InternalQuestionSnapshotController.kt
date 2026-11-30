package br.com.ajadigital.questions.catalog.adapters.`in`.controllers

import br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.requests.QuestionSnapshotsRequest
import br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses.QuestionSnapshotsResponse
import br.com.ajadigital.questions.catalog.application.ports.`in`.ReadQuestionSnapshotsInputPort
import org.springframework.beans.factory.annotation.Value
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
@RestController
class InternalQuestionSnapshotController(
    private val readQuestionSnapshots: ReadQuestionSnapshotsInputPort,
    @Value("\${questions.core.service-token}") serviceToken: String,
) {
    private val expectedToken = serviceToken.toByteArray(StandardCharsets.UTF_8)

    init {
        require(expectedToken.size >= MIN_SERVICE_TOKEN_BYTES) { "Core service credential must contain at least 32 bytes" }
    }

    @PostMapping("/internal/v1/snapshots")
    fun snapshots(
        @RequestHeader(name = "X-AJA-Service-Token", required = false) candidateToken: String?,
        @RequestBody request: QuestionSnapshotsRequest,
    ): QuestionSnapshotsResponse {
        val supplied = candidateToken?.toByteArray(StandardCharsets.UTF_8) ?: ByteArray(0)
        if (!MessageDigest.isEqual(expectedToken, supplied)) throw InvalidQuestionsServiceCredential()
        return QuestionSnapshotsResponse(readQuestionSnapshots.execute(request.ids))
    }
}

private const val MIN_SERVICE_TOKEN_BYTES = 32
