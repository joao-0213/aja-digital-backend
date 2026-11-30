package br.com.ajadigital.email.delivery.configuration

import br.com.ajadigital.email.delivery.application.ports.`in`.ProcessEmailInputPort
import br.com.ajadigital.email.delivery.application.ports.`in`.RedriveEmailInputPort
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeadLetterQueue
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.ports.out.EmailSender
import br.com.ajadigital.email.delivery.application.usecases.ProcessEmailUseCase
import br.com.ajadigital.email.delivery.application.usecases.RedriveDeadEmail
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@Configuration
class DeliveryConfiguration {
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    @Bean
    fun processEmail(
        store: EmailDeliveryStore,
        sender: EmailSender,
    ): ProcessEmailInputPort = ProcessEmailUseCase(store, sender)

    @Bean
    fun redriveDeadEmail(
        store: EmailDeliveryStore,
        queue: EmailDeadLetterQueue,
    ): RedriveEmailInputPort = RedriveDeadEmail(store, queue)
}
