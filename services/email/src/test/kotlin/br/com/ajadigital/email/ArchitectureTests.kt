package br.com.ajadigital.email

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.web.bind.annotation.RestController
import java.nio.file.Files
import java.nio.file.Path

class ArchitectureTests {
    private val production =
        ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("br.com.ajadigital.email")

    @Test
    fun `application and inbound adapters stay behind ports`() {
        val root = Path.of("src/main/kotlin/br/com/ajadigital/email")
        val application = Files.walk(root).use { files ->
            files.filter { it.toString().contains("/application/") && it.toString().endsWith(".kt") }
                .map { Files.readString(it) }.toList()
        }
        assertTrue(application.isNotEmpty())
        assertTrue(application.none { it.contains("org.springframework") || it.contains("javax.sql") || it.contains("com.rabbitmq") })
        val controllers = Files.walk(root).use { files ->
            files.filter { it.fileName.toString().endsWith("Controller.kt") }.map { Files.readString(it) }.toList()
        }
        assertFalse(controllers.any { it.contains("javax.sql.DataSource") || it.contains("ConnectionFactory") })
        assertTrue(Files.exists(root.resolve("health/application/ports/out/HealthProbe.kt")))
    }

    @Test
    fun `annotated HTTP entry points live in feature controller adapters`() {
        httpControllerPlacement().check(production)
    }

    @Test
    fun `annotated Rabbit listeners live in feature worker adapters`() {
        rabbitListenerPlacement().check(production)
    }

    @Test
    fun `Rabbit listener delegates through delivery input ports`() {
        assertAll(
            { rabbitListenerDoesNotUseConcreteProcessor().check(production) },
            { rabbitListenerDoesNotUseDeliveryStore().check(production) },
        )
    }

    @Test
    fun `redrive controller depends on its input port`() {
        redriveControllerUsesInputPort().check(production)
    }

    @Test
    fun `health controller depends on its input port`() {
        healthControllerUsesInputPort().check(production)
    }

    @Test
    fun `application and domain remain framework and adapter free`() {
        applicationAndDomainAreFrameworkAndAdapterFree().check(production)
    }

    @Test
    fun `framework dependency fixture is rejected`() {
        val fixture = ClassFileImporter().importPackages("br.com.ajadigital.email.architecturefixtures.application")
        assertThrows(AssertionError::class.java) {
            applicationAndDomainAreFrameworkAndAdapterFree().check(fixture)
        }
    }

    @Test
    fun `placement rules accept annotated entry point fixtures in target packages`() {
        val fixtures = ClassFileImporter().importPackages("br.com.ajadigital.email.architecturefixtures")
        httpControllerPlacement().check(fixtures)
        rabbitListenerPlacement().check(fixtures)
    }

    private fun httpControllerPlacement(): ArchRule =
        classes().that().areAnnotatedWith(RestController::class.java)
            .should().resideInAPackage("..adapters.in.controllers..")

    private fun rabbitListenerPlacement(): ArchRule =
        methods().that().areAnnotatedWith(RabbitListener::class.java)
            .should().beDeclaredInClassesThat().resideInAPackage("..adapters.in.workers..")

    private fun rabbitListenerDoesNotUseConcreteProcessor(): ArchRule =
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses().that().resideInAPackage("..adapters.in.workers..")
            .should().dependOnClassesThat().haveFullyQualifiedName("br.com.ajadigital.email.delivery.application.usecases.ProcessEmailUseCase")

    private fun rabbitListenerDoesNotUseDeliveryStore(): ArchRule =
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses().that().resideInAPackage("..adapters.in.workers..")
            .should().dependOnClassesThat().haveFullyQualifiedName("br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore")

    private fun redriveControllerUsesInputPort(): ArchRule =
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
            .that().resideInAPackage("..delivery.adapters.in.controllers..")
            .should().dependOnClassesThat().resideInAPackage("..delivery.application.usecases..")

    private fun healthControllerUsesInputPort(): ArchRule =
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
            .that().resideInAPackage("..health.adapters.in.controllers..")
            .should().dependOnClassesThat().resideInAPackage("..health.application.usecases..")

    private fun applicationAndDomainAreFrameworkAndAdapterFree(): ArchRule =
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
            .that().resideInAnyPackage("..application..", "..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "org.springframework..", "com.rabbitmq..", "javax.sql..", "java.sql..",
                "..adapters..", "..configuration..",
            )
}
