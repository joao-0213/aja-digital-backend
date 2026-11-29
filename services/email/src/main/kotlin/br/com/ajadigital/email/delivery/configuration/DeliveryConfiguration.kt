package br.com.ajadigital.email.delivery.configuration

import br.com.ajadigital.email.delivery.application.ports.out.EmailDeadLetterQueue
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.ports.out.EmailSender
import br.com.ajadigital.email.delivery.application.usecases.ProcessIdentityEmail
import br.com.ajadigital.email.delivery.application.usecases.RedriveDeadEmail
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@Configuration
class DeliveryConfiguration {
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    @Bean
    fun processIdentityEmail(
        store: EmailDeliveryStore,
        sender: EmailSender,
    ) = ProcessIdentityEmail(store, sender)

    @Bean
    fun redriveDeadEmail(
        store: EmailDeliveryStore,
        queue: EmailDeadLetterQueue,
    ) = RedriveDeadEmail(store, queue)
}
