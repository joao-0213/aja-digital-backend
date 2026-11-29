package br.com.ajadigital.questions.catalog.adapters.`in`.controllers.handlers

import br.com.ajadigital.questions.catalog.adapters.`in`.controllers.InvalidQuestionsServiceCredential
import br.com.ajadigital.questions.catalog.adapters.out.core.InvalidQuestionSession
import br.com.ajadigital.questions.catalog.adapters.out.core.QuestionAccessForbidden
import br.com.ajadigital.questions.catalog.adapters.out.core.QuestionSessionUnavailable
import br.com.ajadigital.questions.catalog.application.usecases.InvalidQuestionRequest
import br.com.ajadigital.questions.catalog.application.usecases.QuestionCatalogChanged
import br.com.ajadigital.questions.catalog.application.usecases.QuestionNotFound
import br.com.ajadigital.questions.catalog.application.usecases.QuestionPracticeBlocked
import org.springframework.dao.DataAccessException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.util.UUID
@RestControllerAdvice
class QuestionsExceptionHandler {
    @ExceptionHandler(InvalidQuestionSession::class)
    fun unauthorized() = error(HttpStatus.UNAUTHORIZED, "SESSION_REQUIRED", "A valid session is required")

    @ExceptionHandler(QuestionAccessForbidden::class, InvalidQuestionsServiceCredential::class)
    fun forbidden() = error(HttpStatus.FORBIDDEN, "FORBIDDEN", "The operation is not allowed")

    @ExceptionHandler(QuestionNotFound::class)
    fun notFound() = error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource was not found")

    @ExceptionHandler(QuestionPracticeBlocked::class)
    fun practiceBlocked() = error(HttpStatus.CONFLICT, "CONFLICT", "Practice is unavailable during an active quiz attempt")

    @ExceptionHandler(QuestionCatalogChanged::class)
    fun questionChanged() = error(HttpStatus.CONFLICT, "CONFLICT", "Question changed while practice was being resolved")

    @ExceptionHandler(InvalidQuestionRequest::class, HttpMessageNotReadableException::class)
    fun invalid() = error(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Request is invalid")

    @ExceptionHandler(QuestionSessionUnavailable::class)
    fun unavailable() = error(HttpStatus.SERVICE_UNAVAILABLE, "API_UNAVAILABLE", "Service dependencies are unavailable")

    @ExceptionHandler(DataAccessException::class)
    fun persistenceFailure() = error(HttpStatus.INTERNAL_SERVER_ERROR, "PERSISTENCE_FAILED", "Request could not be completed")

    private fun error(
        status: HttpStatus,
        code: String,
        message: String,
    ) = ResponseEntity.status(status).body(
        mapOf("error" to mapOf("code" to code, "message" to message, "requestId" to UUID.randomUUID().toString())),
    )
}
