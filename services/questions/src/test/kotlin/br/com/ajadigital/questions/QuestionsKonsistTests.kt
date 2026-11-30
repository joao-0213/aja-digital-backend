package br.com.ajadigital.questions

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoAnnotationDeclaration
import org.junit.jupiter.api.Test
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.web.bind.annotation.RequestMapping
import java.lang.reflect.Method
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.jvm.kotlinFunction
import kotlin.test.assertNotNull
import kotlin.test.assertTrue as assertCondition

class QuestionsKonsistTests {
    private val production = Konsist.scopeFromProduction()

    @Test
    fun `domain does not import Spring or persistence`() {
        assertCondition(production.domainViolations().isEmpty(), production.domainViolations().joinToString("\n"))
    }

    @Test
    fun `dependencies are injected through constructors`() {
        assertCondition(production.injectionViolations().isEmpty(), production.injectionViolations().joinToString("\n"))
    }

    @Test
    fun `controller signatures expose response data`() {
        val endpoints = production.classes()
            .filter { controller -> controller.annotations.any { it.importedName() in controllerAnnotations } }
            .flatMap { Class.forName(assertNotNull(it.fullyQualifiedName).replace("`", ""), false, javaClass.classLoader).declaredMethods.toList() }
            .filter { AnnotatedElementUtils.hasAnnotation(it, RequestMapping::class.java) }
        assertCondition(endpoints.isNotEmpty(), "No controller endpoints selected")
        val violations = controllerReturnViolations(endpoints)
        assertCondition(violations.isEmpty(), violations.joinToString("\n"))
    }

    @Test
    fun `conventions reject representative violations`() {
        val fixtures = listOf(
            "src/test/kotlin/br/com/ajadigital/questions/architecturefixtures/bad/DomainFrameworkDependency.kt",
            "src/test/kotlin/br/com/ajadigital/questions/architecturefixtures/bad/FieldInjectedDependency.kt",
            "src/test/kotlin/br/com/ajadigital/questions/architecturefixtures/bad/ControllerWithDomainReturn.kt",
        )
        val scopes = fixtures.map(Konsist::scopeFromFile)

        assertCondition(scopes[0].domainViolations().isNotEmpty(), "Domain import rule did not reject its fixture")
        assertCondition(scopes[1].injectionViolations().isNotEmpty(), "Constructor injection rule did not reject its fixture")
        val fixtureEndpoints = listOf(Class.forName(
            "br.com.ajadigital.questions.architecturefixtures.bad.ControllerWithDomainReturn",
            false,
            javaClass.classLoader,
        ).declaredMethods.single { AnnotatedElementUtils.hasAnnotation(it, RequestMapping::class.java) })
        assertCondition(controllerReturnViolations(fixtureEndpoints).isNotEmpty(), "Controller return rule did not reject its fixture")
    }

    private fun KoScope.domainFiles() = files.filter { it.packagee?.name?.split('.')?.contains("domain") == true }

    private fun KoScope.domainViolations(): List<String> {
        val domainFiles = domainFiles()
        if (domainFiles.isEmpty()) return listOf("No domain files selected")
        return domainFiles.flatMap { it.imports }.filterNot { import ->
            forbiddenDomainImports.none(import.name::startsWith) &&
                !(import.name.startsWith("br.com.ajadigital.") && ".adapters." in import.name)
        }.map { it.name }
    }

    private fun KoScope.injectionViolations(): List<String> = buildList {
        properties().filter { property ->
            property.annotations.any { annotation ->
                annotation.isInjectionAnnotation() && (!property.isConstructorDefined || annotation.targetsMember())
            }
        }.forEach { add("${it.containingFile.name}.${it.name}") }
        functions().filter { function -> function.annotations.any { it.isInjectionAnnotation() } }
            .forEach { add("${it.containingFile.name}.${it.name}") }
    }

    private fun controllerReturnViolations(endpoints: List<Method>): List<String> = endpoints.mapNotNull(::returnViolation)

    private fun returnViolation(method: Method): String? {
        val type = assertNotNull(method.kotlinFunction).returnType
        return if (type.isTransportReturnType()) null else "${method.declaringClass.simpleName}.${method.name}: $type"
    }

    private fun KType.isTransportReturnType(): Boolean {
        val name = (classifier as? KClass<*>)?.qualifiedName ?: return false
        val internalType = name.startsWith("br.com.ajadigital.") && internalPackages.any { it in name }
        return !internalType && persistencePackages.none(name::startsWith) && arguments.all { it.type?.isTransportReturnType() == true }
    }

    private fun KoAnnotationDeclaration.isInjectionAnnotation(): Boolean = importedName() in injectionAnnotations

    private fun KoAnnotationDeclaration.importedName(): String = containingFile.imports.firstOrNull { it.alias?.name == name }?.name?.substringAfterLast('.') ?: name

    private fun KoAnnotationDeclaration.targetsMember(): Boolean = listOf("@field:", "@get:", "@set:", "@setparam:", "@delegate:", "@all:").any(text::startsWith)

    private companion object {
        val persistencePackages = listOf(
            "java.sql.", "javax.sql.", "jakarta.persistence.", "javax.persistence.", "org.hibernate.",
            "org.jooq.", "org.jetbrains.exposed.", "org.flywaydb.", "org.postgresql.",
        )
        val forbiddenDomainImports = persistencePackages + "org.springframework."
        val internalPackages = listOf(".domain.", ".adapters.out.", ".application.usecases.", ".application.ports.")
        val injectionAnnotations = setOf("Autowired", "Inject", "Resource", "Value", "PersistenceContext", "PersistenceUnit")
        val controllerAnnotations = setOf("Controller", "RestController")
    }
}
