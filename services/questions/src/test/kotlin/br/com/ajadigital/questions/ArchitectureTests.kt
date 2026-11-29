package br.com.ajadigital.questions

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaMethod
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import br.com.ajadigital.questions.architecturefixtures.bad.MisplacedQuestionsController
import br.com.ajadigital.questions.architecturefixtures.bad.QuestionController as DirectCatalogReaderController
import br.com.ajadigital.questions.catalog.adapters.`in`.controllers.bad.HealthController as CatalogHealthController
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.web.bind.annotation.RestController
import java.nio.file.Files
import java.nio.file.Path

class ArchitectureTests {
    @Test
    fun `all rest controllers live in a feature inbound package`() {
        val production = ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("br.com.ajadigital.questions")
        assertTrue(production.any { it.isAnnotatedWith(RestController::class.java) }, "No production REST controllers selected")
        controllerPackageRule().check(production)
        listOf(
            "QuestionController" to "..catalog.adapters.in.controllers..",
            "InternalQuestionSnapshotController" to "..catalog.adapters.in.controllers..",
            "HealthController" to "..health.adapters.in.controllers..",
        ).forEach { (name, packageName) ->
            assertTrue(production.any { it.isAnnotatedWith(RestController::class.java) && it.simpleName == name }, "Missing $name")
            controllerOwnershipRule(name, packageName).check(production)
        }
    }

    @Test
    fun `rest controller package rule rejects misplaced controllers`() {
        val fixture = ClassFileImporter().importClasses(MisplacedQuestionsController::class.java)
        val findings = controllerPackageRule().evaluate(fixture).failureReport.details
        assertFalse(findings.isEmpty(), findings.joinToString("\n"))
    }

    @Test
    fun `health ownership rule rejects controller in catalog package`() {
        val fixture = ClassFileImporter().importClasses(CatalogHealthController::class.java)
        val findings = controllerOwnershipRule("HealthController", "..health.adapters.in.controllers..")
            .evaluate(fixture).failureReport.details
        assertFalse(findings.isEmpty(), findings.joinToString("\n"))
    }

    @Test
    fun `catalog read handlers call named input ports`() {
        val production = ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("br.com.ajadigital.questions")
        catalogReadRule().check(production)
    }

    @Test
    fun `catalog read rule rejects direct reader call from list handler`() {
        val fixture = ClassFileImporter().importClasses(DirectCatalogReaderController::class.java)
        val findings = catalogReadRule().evaluate(fixture).failureReport.details.joinToString("\n")
        assertTrue(findings.contains("directly calls br.com.ajadigital.questions.catalog.application.usecases.ReadQuestionCatalog.get"), findings)
    }

    @Test
    fun `application and inbound adapters stay behind ports`() {
        val root = Path.of("src/main/kotlin/br/com/ajadigital/questions")
        val application = Files.walk(root).use { files ->
            files.filter { it.toString().contains("/application/") && it.toString().endsWith(".kt") }
                .map { Files.readString(it) }.toList()
        }
        assertTrue(application.isNotEmpty())
        assertTrue(application.none { it.contains("org.springframework") || it.contains("javax.sql") || it.contains("com.rabbitmq") })
        val controllers = Files.walk(root).use { files ->
            files.filter { it.fileName.toString().endsWith("Controller.kt") }
                .map { Files.readString(it) }.toList()
        }
        assertFalse(controllers.any { it.contains("javax.sql.DataSource") || it.contains("ConnectionFactory") })
        assertTrue(Files.exists(root.resolve("health/application/ports/out/HealthProbe.kt")))
    }

    private fun controllerPackageRule() = classes().that().areAnnotatedWith(RestController::class.java)
        .should().resideInAnyPackage("..catalog.adapters.in.controllers..", "..health.adapters.in.controllers..")

    private fun controllerOwnershipRule(
        name: String,
        packageName: String,
    ) = classes().that().areAnnotatedWith(RestController::class.java).and().haveSimpleName(name)
        .should().resideInAPackage(packageName)

    private fun catalogReadRule() = classes().that()
        .haveSimpleName("QuestionController").or().haveSimpleName("InternalQuestionSnapshotController")
        .should(object : ArchCondition<JavaClass>("route list, get, and snapshots through their catalog input ports") {
            override fun check(item: JavaClass, events: ConditionEvents) {
                val handlers = when (item.simpleName) {
                    "QuestionController" -> mapOf("list" to "ListQuestionsInputPort", "get" to "GetQuestionInputPort")
                    else -> mapOf("snapshots" to "ReadQuestionSnapshotsInputPort")
                }
                item.methods.filter { it.name in handlers.keys }.forEach { method: JavaMethod ->
                    val calls = method.methodCallsFromSelf
                    calls.filter { it.target.owner.name.endsWith("ReadQuestionCatalog") }.forEach { call ->
                        events.add(SimpleConditionEvent.violated(item, "${method.fullName} directly calls ${call.target.fullName}"))
                    }
                    val portName = handlers.getValue(method.name)
                    if (calls.none { it.target.owner.simpleName == portName }) {
                        events.add(SimpleConditionEvent.violated(item, "${method.fullName} does not call $portName"))
                    }
                }
            }
        })
}
