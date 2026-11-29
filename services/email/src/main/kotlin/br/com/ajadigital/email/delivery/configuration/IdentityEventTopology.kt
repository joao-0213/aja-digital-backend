package br.com.ajadigital.email.delivery.configuration

import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.QueueBuilder
import org.springframework.amqp.core.TopicExchange
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

private const val EMAIL_EVENTS_QUEUE = "email.identity.events"
private const val EMAIL_RETRY_QUEUE = "email.identity.retry"
private const val EMAIL_DEAD_LETTER_QUEUE = "email.identity.dlq"

@Configuration
class IdentityEventTopology(@Value("\${email.retry.delay-ms:5000}") private val retryDelayMs: Int) {
    @Bean fun identityEventsExchange() = TopicExchange("aja.events", true, false)

    @Bean fun identityEventsQueue() = QueueBuilder.durable(EMAIL_EVENTS_QUEUE)
        .withArgument("x-dead-letter-exchange", "")
        .withArgument("x-dead-letter-routing-key", EMAIL_DEAD_LETTER_QUEUE)
        .build()

    @Bean fun identityRetryQueue() = QueueBuilder.durable(EMAIL_RETRY_QUEUE)
        .withArgument("x-message-ttl", retryDelayMs)
        .withArgument("x-dead-letter-exchange", "")
        .withArgument("x-dead-letter-routing-key", EMAIL_EVENTS_QUEUE)
        .build()

    @Bean fun identityDeadLetterQueue() = QueueBuilder.durable(EMAIL_DEAD_LETTER_QUEUE).build()

    @Bean fun confirmationBinding(exchange: TopicExchange) = BindingBuilder.bind(identityEventsQueue()).to(exchange)
        .with("identity.email-confirmation-requested")

    @Bean fun resetBinding(exchange: TopicExchange) = BindingBuilder.bind(identityEventsQueue()).to(exchange)
        .with("identity.password-reset-requested")

    @Bean fun announcementBinding(exchange: TopicExchange) = BindingBuilder.bind(identityEventsQueue()).to(exchange)
        .with("academic.announcement-notification-requested")
}
