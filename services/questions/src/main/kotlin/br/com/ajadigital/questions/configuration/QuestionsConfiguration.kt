package br.com.ajadigital.questions.configuration

import br.com.ajadigital.questions.catalog.application.ports.out.QuestionCatalog
import br.com.ajadigital.questions.catalog.application.usecases.ReadQuestionCatalog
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
}
