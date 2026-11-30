package br.com.ajadigital.questions.catalog

import br.com.ajadigital.questions.catalog.application.models.PracticeQuestionCommand
import br.com.ajadigital.questions.catalog.application.models.PracticeQuestionResult
import br.com.ajadigital.questions.catalog.application.ports.out.CoreSessionIntrospection
import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.application.usecases.InvalidQuestionRequest
import br.com.ajadigital.questions.catalog.application.usecases.PracticeQuestionUseCase
import br.com.ajadigital.questions.catalog.application.usecases.QuestionCatalogChanged
import br.com.ajadigital.questions.catalog.application.usecases.QuestionNotFound
import br.com.ajadigital.questions.catalog.application.usecases.QuestionPracticeBlocked
import br.com.ajadigital.questions.catalog.domain.models.Question
import br.com.ajadigital.questions.catalog.domain.models.QuestionFilters
import br.com.ajadigital.questions.catalog.domain.models.QuestionImage
import br.com.ajadigital.questions.catalog.domain.models.QuestionPage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.Instant

class PracticeQuestionInputPortTests {
    @Test
    fun `practice orders session lookup validation block check and catalog reread`() {
        val calls = mutableListOf<String>()
        val useCase = practice(
            catalog = catalog(listOf(question())) { calls += "catalog" },
            sessions = sessions(calls, blocked = { calls += "block"; false }),
        )

        val result = useCase.execute(command())

        assertEquals(listOf("session", "catalog", "block", "catalog"), calls)
        assertEquals(PracticeQuestionResult("q1", 1, 1, true, "Explanation"), result)
    }

    @Test
    fun `practice validates session question unexpected query and choice in order`() {
        val calls = mutableListOf<String>()
        val useCase = practice(
            catalog = catalog(emptyList()) { calls += "catalog" },
            sessions = sessions(calls, require = { calls += "session" }),
        )

        assertThrows(QuestionNotFound::class.java) {
            useCase.execute(command(questionId = "missing", hasUnexpectedParameters = true, choice = 99))
        }
        assertEquals(listOf("session", "catalog"), calls)

        calls.clear()
        val questionUseCase = practice(
            catalog = catalog(listOf(question())) { calls += "catalog" },
            sessions = sessions(calls, require = { calls += "session" }),
        )
        assertThrows(InvalidQuestionRequest::class.java) {
            questionUseCase.execute(command(hasUnexpectedParameters = true, choice = 99))
        }
        assertEquals(listOf("session", "catalog"), calls)

        calls.clear()
        assertThrows(InvalidQuestionRequest::class.java) { questionUseCase.execute(command(choice = 99)) }
        assertEquals(listOf("session", "catalog"), calls)
    }

    @Test
    fun `practice rereads changed revision and revalidates choice before returning correction`() {
        val calls = mutableListOf<String>()
        val questions = listOf(question(), question(revision = 2, correctOption = 0, explanation = "Updated"))
        val useCase = practice(
            catalog = sequenceCatalog(questions) { calls += "catalog" },
            sessions = sessions(calls, blocked = { calls += "block"; false }),
        )

        val result = useCase.execute(command())

        assertEquals(listOf("session", "catalog", "block", "catalog", "block", "catalog"), calls)
        assertEquals(PracticeQuestionResult("q1", 1, 0, false, "Updated"), result)

        val removedChoice = practice(
            catalog = sequenceCatalog(listOf(question(), question(revision = 2, options = listOf("Only one")))) {},
            sessions = sessions(mutableListOf(), blocked = { false }),
        )
        assertThrows(InvalidQuestionRequest::class.java) { removedChoice.execute(command()) }
    }

    @Test
    fun `practice keeps the two attempt bound when revisions keep changing`() {
        var blockChecks = 0
        var reads = 0
        val useCase = practice(
            catalog = sequenceCatalog(listOf(question(), question(revision = 2), question(revision = 3))) { reads++ },
            sessions = sessions(mutableListOf(), blocked = { blockChecks++; false }),
        )

        assertThrows(QuestionCatalogChanged::class.java) { useCase.execute(command()) }
        assertEquals(2, blockChecks)
        assertEquals(3, reads)
    }

    @Test
    fun `practice does not expose correction when blocked or dependencies fail`() {
        val blocked = practice(catalog(listOf(question())) {}, sessions(mutableListOf(), blocked = { true }))
        assertThrows(QuestionPracticeBlocked::class.java) { blocked.execute(command()) }

        val inactive = practice(
            catalog = catalog(listOf(question())) { throw AssertionError("Catalog must not be read") },
            sessions = sessions(mutableListOf(), require = { throw IllegalStateException("inactive") }),
        )
        assertThrows(IllegalStateException::class.java) { inactive.execute(command()) }

        val unavailable = practice(
            catalog = catalog(listOf(question())) {},
            sessions = sessions(mutableListOf(), blocked = { throw IllegalStateException("Core unavailable") }),
        )
        assertThrows(IllegalStateException::class.java) { unavailable.execute(command()) }
    }
}

private fun command(
    questionId: String = "q1",
    choice: Int? = 1,
    validChoiceBody: Boolean = true,
    hasUnexpectedParameters: Boolean = false,
) = PracticeQuestionCommand(null, questionId, choice, validChoiceBody, hasUnexpectedParameters)

private fun practice(catalog: QuestionCatalog, sessions: CoreSessionIntrospection) = PracticeQuestionUseCase(catalog, sessions)

private fun sessions(
    calls: MutableList<String>,
    require: () -> Unit = { calls += "session" },
    blocked: () -> Boolean = { calls += "block"; false },
) = object : CoreSessionIntrospection {
    override fun requireActiveSession(cookie: String?) = require()
    override fun practiceBlocked(cookie: String?, questionId: String) = blocked()
}

private fun catalog(questions: List<Question>, onRead: () -> Unit) = object : QuestionCatalog {
    override fun findPage(filters: QuestionFilters, page: Int, pageSize: Int, sort: String) = QuestionPage(emptyList(), page, pageSize, 0)
    override fun findAvailable(id: String): Question? {
        onRead()
        return questions.firstOrNull { it.id == id }
    }
    override fun findAvailableBatch(ids: List<String>) = emptyList<Question>()
}

private fun sequenceCatalog(questions: List<Question>, onRead: () -> Unit) = object : QuestionCatalog {
    private var index = 0
    override fun findPage(filters: QuestionFilters, page: Int, pageSize: Int, sort: String) = QuestionPage(emptyList(), page, pageSize, 0)
    override fun findAvailable(id: String): Question? {
        onRead()
        return questions.getOrNull(index++) ?: questions.lastOrNull()
    }
    override fun findAvailableBatch(ids: List<String>) = emptyList<Question>()
}

private fun question(
    revision: Int = 1,
    options: List<String> = listOf("Wrong", "Right"),
    correctOption: Int = 1,
    explanation: String = "Explanation",
) = Question(
    "q1", revision, Instant.parse("2025-01-01T12:00:00Z"), "Math", "Topic", "easy", "AJA", 2025,
    "Question", options, correctOption, explanation, QuestionImage("file1", "image"),
)
