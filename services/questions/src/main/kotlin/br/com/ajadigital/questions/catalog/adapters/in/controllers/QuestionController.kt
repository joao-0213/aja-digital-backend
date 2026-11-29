package br.com.ajadigital.questions.catalog.adapters.`in`.controllers

import br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses.QuestionPractice
import br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses.QuestionPracticeImage
import br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses.QuestionPracticePage
import br.com.ajadigital.questions.catalog.adapters.`in`.controllers.models.responses.QuestionPracticeResult
import br.com.ajadigital.questions.catalog.adapters.out.core.QuestionPracticeBlocked
import br.com.ajadigital.questions.catalog.application.ports.out.CoreSessionIntrospection
import br.com.ajadigital.questions.catalog.application.usecases.InvalidQuestionRequest
import br.com.ajadigital.questions.catalog.application.usecases.QuestionCatalogChanged
import br.com.ajadigital.questions.catalog.application.usecases.ReadQuestionCatalog
import br.com.ajadigital.questions.catalog.domain.models.Question
import br.com.ajadigital.questions.catalog.domain.models.QuestionFilters
import jakarta.servlet.http.HttpServletRequest
import org.springframework.beans.factory.annotation.Value
import org.springframework.web.bind.annotation.CookieValue
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import tools.jackson.databind.JsonNode

@RestController
class QuestionController(
    private val readQuestionCatalog: ReadQuestionCatalog,
    private val coreSessionIntrospection: CoreSessionIntrospection,
    @Value("\${questions.core.public-api-url}") publicCoreApiUrl: String,
) {
    private val fileContentBaseUrl = "${publicCoreApiUrl.trimEnd('/')}/files/"

    @GetMapping("/api/v1/questions")
    fun list(
        @CookieValue(name = "aja_session", required = false) cookie: String?,
        @RequestParam(required = false) page: String?,
        @RequestParam(required = false) pageSize: String?,
        @RequestParam(required = false) sort: String?,
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) subject: String?,
        @RequestParam(required = false) topic: String?,
        @RequestParam(required = false) difficulty: String?,
        @RequestParam(required = false) institution: String?,
        @RequestParam(required = false) year: String?,
        request: HttpServletRequest,
    ): QuestionPracticePage {
        coreSessionIntrospection.requireActiveSession(cookie)
        if (request.parameterMap.keys.any { it !in listQueryParameters }) throw InvalidQuestionRequest()
        val pageNumber = integer(page, 1, 1)
        val size = integer(pageSize, 20, 1, 100)
        val yearNumber = year?.let { integer(it, 0, 0) }
        if (difficulty != null && difficulty !in setOf("easy", "medium", "hard")) throw InvalidQuestionRequest()
        val result =
            readQuestionCatalog.list(
                QuestionFilters(q, subject, topic, difficulty, institution, yearNumber),
                pageNumber,
                size,
                sort ?: "id",
            )
        return QuestionPracticePage(result.items.map { it.toPractice() }, result.page, result.pageSize, result.total)
    }

    @GetMapping("/api/v1/questions/{id}")
    fun get(
        @CookieValue(name = "aja_session", required = false) cookie: String?,
        @PathVariable id: String,
        request: HttpServletRequest,
    ): QuestionPractice {
        coreSessionIntrospection.requireActiveSession(cookie)
        if (request.parameterMap.isNotEmpty()) throw InvalidQuestionRequest()
        return readQuestionCatalog.get(id).toPractice()
    }

    @PostMapping("/api/v1/questions/{id}/practice")
    fun practice(
        @CookieValue(name = "aja_session", required = false) cookie: String?,
        @PathVariable id: String,
        @RequestBody body: JsonNode,
        request: HttpServletRequest,
    ): QuestionPracticeResult {
        coreSessionIntrospection.requireActiveSession(cookie)
        var question = readQuestionCatalog.get(id)
        if (request.parameterMap.isNotEmpty()) throw InvalidQuestionRequest()
        val choice = practiceChoice(body, question)
        repeat(2) {
            val blocked = coreSessionIntrospection.practiceBlocked(cookie, id)
            val current = readQuestionCatalog.get(id)
            if (current.revision == question.revision) {
                if (blocked) throw QuestionPracticeBlocked()
                return QuestionPracticeResult(id, choice, current.correctOption, choice == current.correctOption, current.explanation)
            }
            question = current
            practiceChoice(body, current)
        }
        throw QuestionCatalogChanged()
    }

    private fun practiceChoice(
        body: JsonNode,
        question: Question,
    ): Int {
        if (!body.isObject || body.properties().map { it.key }.toSet() != setOf("choice")) throw InvalidQuestionRequest()
        return body
            .get("choice")
            ?.takeIf { it.isIntegralNumber && it.canConvertToInt() }
            ?.intValue()
            ?.takeIf { it in question.options.indices } ?: throw InvalidQuestionRequest()
    }

    private fun Question.toPractice() = QuestionPractice(
        id,
        subject,
        topic,
        difficulty,
        institution,
        year,
        statement,
        options,
        image?.let { QuestionPracticeImage("$fileContentBaseUrl${it.fileId}/content", it.alt) },
    )

    private fun integer(
        value: String?,
        default: Int,
        minimum: Int,
        maximum: Int = Int.MAX_VALUE,
    ): Int {
        if (value == null) return default
        val parsed = value.toIntOrNull() ?: throw InvalidQuestionRequest()
        if (parsed < minimum || parsed > maximum) throw InvalidQuestionRequest()
        return parsed
    }

    private companion object {
        val listQueryParameters = setOf("page", "pageSize", "sort", "q", "subject", "topic", "difficulty", "institution", "year")
    }
}
