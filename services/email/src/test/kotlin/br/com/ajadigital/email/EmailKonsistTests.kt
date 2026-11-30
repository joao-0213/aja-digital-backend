package br.com.ajadigital.email

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoAnnotationDeclaration
import com.lemonappdev.konsist.api.declaration.KoPropertyDeclaration
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Assertions.assertTrue as assertCondition
import org.junit.jupiter.api.Test
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.web.bind.annotation.RequestMapping
import java.lang.reflect.Method
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.jvm.kotlinFunction
import kotlin.test.assertNotNull

class EmailKonsistTests {
    private val production = Konsist.scopeFromProduction()
    private val fixtures = Konsist.scopeFromDirectory("src/test/kotlin/br/com/ajadigital/email/architecturefixtures/konsist")

    @Test
    fun `domain does not import Spring persistence or adapters`() {
        val domainFiles = production.files.filter { it.packagee?.name?.split('.')?.contains("domain") == true }
        assertCondition(domainFiles.isNotEmpty(), "No domain files selected")
        domainFiles.flatMap { it.imports }.assertTrue { !it.violatesDomainDependencyRule() }

        val fixtureImports = fixtures.files
            .filter { it.packagee?.name?.contains(".domain.") == true }
            .flatMap { it.imports }
        assertCondition(fixtureImports.any { it.violatesDomainDependencyRule() }, "Domain violation fixture was not detected")
    }

    @Test
    fun `dependencies are injected through constructors`() {
        production.properties().assertTrue { !it.violatesConstructorInjectionRule() }
        production.functions().assertTrue { function -> function.annotations.none { it.isInjectionAnnotation() } }

        val fixtureProperty = fixtures.properties().single { it.name == "dependency" }
        assertCondition(fixtureProperty.violatesConstructorInjectionRule(), "Field injection fixture was not detected")
    }

    @Test
    fun `controller signatures expose response data`() {
        val violations = controllerMethods(production).mapNotNull(::returnViolation)
        assertCondition(controllerMethods(production).isNotEmpty(), "No controller endpoints selected")
        assertCondition(violations.isEmpty(), violations.joinToString("\n"))

        val fixtureViolations = controllerMethods(fixtures).mapNotNull(::returnViolation)
        assertCondition(fixtureViolations.any { it.contains("RedriveEmailInputPort") }, "Internal response type fixture was not detected")
    }

    private fun controllerMethods(scope: com.lemonappdev.konsist.api.container.KoScope): List<Method> =
        scope.classes()
            .filter { controller -> controller.annotations.any { it.importedName() in controllerAnnotations } }
            .flatMap { Class.forName(assertNotNull(it.fullyQualifiedName).replace("`", ""), false, javaClass.classLoader).declaredMethods.toList() }
            .filter { AnnotatedElementUtils.hasAnnotation(it, RequestMapping::class.java) }

    private fun returnViolation(method: Method): String? {
        val type = assertNotNull(method.kotlinFunction).returnType
        return if (type.isTransportReturnType()) null else "${method.declaringClass.simpleName}.${method.name}: $type"
    }

    private fun KType.isTransportReturnType(): Boolean {
        val name = (classifier as? KClass<*>)?.qualifiedName ?: return false
        val internalType = name.startsWith("br.com.ajadigital.email.") && internalPackages.any { it in name }
        return !internalType && persistencePackages.none(name::startsWith) && arguments.all { it.type?.isTransportReturnType() == true }
    }

    private fun KoPropertyDeclaration.violatesConstructorInjectionRule(): Boolean =
        annotations.any { it.isInjectionAnnotation() && (!isConstructorDefined || it.targetsMember()) }

    private fun com.lemonappdev.konsist.api.declaration.KoImportDeclaration.violatesDomainDependencyRule(): Boolean =
        forbiddenDomainImports.any(name::startsWith) ||
            (name.startsWith("br.com.ajadigital.email.") && ".adapters." in name)

    private fun KoAnnotationDeclaration.isInjectionAnnotation(): Boolean = importedName() in injectionAnnotations

    private fun KoAnnotationDeclaration.importedName(): String =
        containingFile.imports.firstOrNull { it.alias?.name == name }?.name?.substringAfterLast('.') ?: name

    private fun KoAnnotationDeclaration.targetsMember(): Boolean =
        listOf("@field:", "@get:", "@set:", "@setparam:", "@delegate:", "@all:").any(text::startsWith)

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
