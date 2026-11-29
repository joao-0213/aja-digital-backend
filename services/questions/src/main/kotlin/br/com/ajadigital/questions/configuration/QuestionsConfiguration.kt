package br.com.ajadigital.questions.configuration

import br.com.ajadigital.questions.catalog.application.ports.out.CoreSessionIntrospection
import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.application.usecases.GetQuestion
import br.com.ajadigital.questions.catalog.application.usecases.ListQuestions
import br.com.ajadigital.questions.catalog.application.usecases.PracticeQuestionUseCase
import br.com.ajadigital.questions.catalog.application.usecases.ReadQuestionCatalog
import br.com.ajadigital.questions.catalog.application.usecases.ReadQuestionSnapshots
import br.com.ajadigital.questions.health.application.ports.out.HealthProbe
import br.com.ajadigital.questions.health.application.usecases.CheckServiceHealth
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class QuestionsConfiguration {
    @Bean
    fun checkServiceHealth(probe: HealthProbe) = CheckServiceHealth(probe)

    @Bean
    fun readQuestionCatalog(catalog: QuestionCatalog) = ReadQuestionCatalog(catalog)

    @Bean
    fun listQuestions(catalog: QuestionCatalog, sessions: CoreSessionIntrospection) = ListQuestions(catalog, sessions)

    @Bean
    fun getQuestion(catalog: QuestionCatalog, sessions: CoreSessionIntrospection) = GetQuestion(catalog, sessions)

    @Bean
    fun readQuestionSnapshots(catalog: QuestionCatalog) = ReadQuestionSnapshots(catalog)

    @Bean
    fun practiceQuestion(catalog: QuestionCatalog, sessions: CoreSessionIntrospection) = PracticeQuestionUseCase(catalog, sessions)
}
