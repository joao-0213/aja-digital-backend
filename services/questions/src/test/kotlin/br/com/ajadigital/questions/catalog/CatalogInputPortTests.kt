package br.com.ajadigital.questions.catalog

import br.com.ajadigital.questions.catalog.application.ports.`in`.ListQuestionsQuery
import br.com.ajadigital.questions.catalog.application.ports.out.CoreSessionIntrospection
import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.application.usecases.GetQuestion
import br.com.ajadigital.questions.catalog.application.usecases.InvalidQuestionRequest
import br.com.ajadigital.questions.catalog.application.usecases.ListQuestions
import br.com.ajadigital.questions.catalog.application.usecases.QuestionNotFound
import br.com.ajadigital.questions.catalog.application.usecases.ReadQuestionSnapshots
import br.com.ajadigital.questions.catalog.domain.models.Question
import br.com.ajadigital.questions.catalog.domain.models.QuestionFilters
import br.com.ajadigital.questions.catalog.domain.models.QuestionImage
import br.com.ajadigital.questions.catalog.domain.models.QuestionPage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

class CatalogInputPortTests {
    @Test
    fun `list authenticates before validating query parameters`() {
        val calls = mutableListOf<String>()
        val sessions = sessions { calls += "session"; throw IllegalStateException("inactive") }
        val catalog = catalog(listOf(question("q1"))) { calls += "catalog" }

        assertThrows(IllegalStateException::class.java) {
            ListQuestions(catalog, sessions).execute("bad", query(unexpectedParameters = setOf("unknown")))
        }
        assertEquals(listOf("session"), calls)
    }

    @Test
    fun `list validates and applies defaults after session check`() {
        val calls = mutableListOf<String>()
        val catalog = catalog(listOf(question("q1"))) { calls += "catalog" }
        val result = ListQuestions(catalog, sessions { calls += "session" }).execute("cookie", query())

        assertEquals(listOf("session", "catalog"), calls)
        assertEquals(1, result.page)
        assertEquals(20, result.pageSize)
        assertEquals(1L, result.total)
    }

    @Test
    fun `detail authenticates before rejecting unexpected query parameters`() {
        val calls = mutableListOf<String>()
        val catalog = catalog(listOf(question("q1"))) { calls += "catalog" }
        assertThrows(IllegalStateException::class.java) {
            GetQuestion(catalog, sessions { calls += "session"; throw IllegalStateException("inactive") })
                .execute("bad", "invalid id", true)
        }
        assertEquals(listOf("session"), calls)
    }

    @Test
    fun `snapshot validates batch and returns request order`() {
        val catalog = catalog(listOf(question("q1"), question("q2"))) {}
        val snapshots = ReadQuestionSnapshots(catalog).execute(listOf("q2", "q1"))
        assertEquals(listOf("q2", "q1"), snapshots.map { it.questionId })
        assertThrows(InvalidQuestionRequest::class.java) { ReadQuestionSnapshots(catalog).execute(listOf("q1", "q1")) }
        assertThrows(QuestionNotFound::class.java) { ReadQuestionSnapshots(catalog).execute(listOf("q1", "q3")) }
    }

    @Test
    fun `catalog contract holds for the use case substitute`() {
        val catalog = catalog(listOf(question("q-image", subject = "Science"), question("q1"), question("q2"), question("q-withdrawn")), withdrawn = setOf("q-withdrawn")) {}
        QuestionCatalogContract.assertPaginationAvailabilityAndOrdering(catalog)
    }
}

internal object QuestionCatalogContract {
    fun assertPaginationAvailabilityAndOrdering(catalog: QuestionCatalog) {
        val first = catalog.findPage(QuestionFilters(), 1, 2, "id")
        val second = catalog.findPage(QuestionFilters(), 2, 2, "id")
        assertEquals(listOf("q-image", "q1"), first.items.map(Question::id))
        assertEquals(listOf("q2"), second.items.map(Question::id))
        assertEquals(3L, first.total)
        assertEquals(first.total, second.total)
        assertFalse(catalog.findAvailable("q-withdrawn")?.id == "q-withdrawn")
    }
}

private fun query(unexpectedParameters: Set<String> = emptySet()) = ListQuestionsQuery(
    null, null, null, null, null, null, null, null, null, unexpectedParameters,
)

private fun sessions(require: () -> Unit) = object : CoreSessionIntrospection {
    override fun requireActiveSession(cookie: String?) = require()
    override fun practiceBlocked(cookie: String?, questionId: String) = false
}

private fun catalog(
    questions: List<Question>,
    withdrawn: Set<String> = emptySet(),
    onRead: () -> Unit,
) = object : QuestionCatalog {
    private val available = questions.filterNot { it.id in withdrawn }

    override fun findPage(filters: QuestionFilters, page: Int, pageSize: Int, sort: String): QuestionPage {
        onRead()
        val sorted = if (sort == "-id") available.sortedByDescending(Question::id) else available.sortedBy(Question::id)
        val matching = sorted.filter { filters.subject == null || it.subject == filters.subject }
        return QuestionPage(matching.drop((page - 1) * pageSize).take(pageSize), page, pageSize, matching.size.toLong())
    }

    override fun findAvailable(id: String): Question? {
        onRead()
        return available.firstOrNull { it.id == id }
    }

    override fun findAvailableBatch(ids: List<String>): List<Question> {
        onRead()
        return ids.mapNotNull { id -> available.firstOrNull { it.id == id } }
    }
}

private fun question(id: String, subject: String = "Math") = Question(
    id, 1, Instant.parse("2025-01-01T12:00:00Z"), subject, "Topic", "easy", "AJA", 2025,
    "Question", listOf("A", "B"), 0, "Answer", if (id == "q-image") QuestionImage("file1", "image") else null,
)
