package br.com.ajadigital.email.delivery.adapters.`in`.workers

import br.com.ajadigital.email.delivery.application.models.AnnouncementEmail
import br.com.ajadigital.email.delivery.application.models.IdentityEmail
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryOutcome
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.usecases.ProcessIdentityEmail
import com.rabbitmq.client.AMQP
import com.rabbitmq.client.Channel
import org.springframework.amqp.core.Message
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val EMAIL_EVENTS_QUEUE = "email.identity.events"
private const val EMAIL_RETRY_QUEUE = "email.identity.retry"
private const val EMAIL_DEAD_LETTER_QUEUE = "email.identity.dlq"

@Component
class IdentityEventConsumer(
    private val rabbit: RabbitTemplate,
    private val mapper: ObjectMapper,
    private val process: ProcessIdentityEmail,
    private val deliveryStore: EmailDeliveryStore,
    @Value("\${email.outbox.encryption-key}") keyBase64: String,
) {
    private val key = Base64.getDecoder().decode(keyBase64).also { require(it.size == 32) }
    private val keyId = MessageDigest.getInstance("SHA-256").digest(key).take(8).joinToString("") { "%02x".format(it) }

    @RabbitListener(queues = [EMAIL_EVENTS_QUEUE], ackMode = "MANUAL")
    fun consume(message: Message, channel: Channel) {
        val tag = message.messageProperties.deliveryTag
        val email = try {
            decode(message.body)
        } catch (_: Exception) {
            runCatching {
                val envelope = mapper.readTree(message.body)
                val id = envelope.path("id").asText().takeIf(String::isNotBlank)
                if (id != null) deliveryStore.recordPoison(id, envelope.path("eventType").asText("unknown"))
            }
            channel.basicNack(tag, false, false)
            return
        }
        val outcome = when (email) {
            is IdentityWork -> process.process(email.value)
            is AnnouncementWork -> process.processAnnouncement(email.value)
        }
        when (outcome) {
            DeliveryOutcome.ACKNOWLEDGED -> channel.basicAck(tag, false)
            DeliveryOutcome.DEAD -> channel.basicNack(tag, false, false)
            DeliveryOutcome.RETRY -> {
                rabbit.execute { retryChannel ->
                    retryChannel.confirmSelect()
                    retryChannel.basicPublish(
                        "",
                        EMAIL_RETRY_QUEUE,
                        false,
                        AMQP.BasicProperties.Builder().deliveryMode(2).contentType("application/json").build(),
                        message.body,
                    )
                    retryChannel.waitForConfirmsOrDie(PUBLISH_CONFIRM_TIMEOUT_MILLIS)
                }
                channel.basicAck(tag, false)
            }
        }
    }

    private fun decode(body: ByteArray): EmailWork {
        val envelope = mapper.readTree(body)
        val id = envelope.path("id").asText().takeIf(String::isNotBlank) ?: error("missing event id")
        val type = envelope.path("eventType").asText()
        require(type == "identity.email-confirmation-requested" || type == "identity.password-reset-requested" || type == "academic.announcement-notification-requested")
        require(envelope.path("version").asInt() == 1 && envelope.path("keyId").asText() == keyId)
        val nonce = Base64.getDecoder().decode(envelope.path("nonce").asText())
        val ciphertext = Base64.getDecoder().decode(envelope.path("ciphertext").asText())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD("$id|$type|1".toByteArray())
        val payload = mapper.readTree(cipher.doFinal(ciphertext))
        val recipient = payload.path("recipient").asText().takeIf(String::isNotBlank) ?: error("missing recipient")
        if (type == "academic.announcement-notification-requested") {
            require(payload.path("announcementId").asText().isNotBlank() && payload.path("recipientId").asText().isNotBlank() && payload.path("revision").asInt() > 0)
            val title = payload.path("title").asText().takeIf(String::isNotBlank) ?: error("missing title")
            val text = payload.path("body").asText()
            return AnnouncementWork(AnnouncementEmail(id, type, recipient, title, text, payload.path("announcementId").asText()))
        }
        val purpose = payload.path("purpose").asText()
        require(purpose == if (type == "identity.email-confirmation-requested") "email_confirmation" else "password_reset")
        val token = payload.path("token").asText().takeIf(String::isNotBlank) ?: error("missing token")
        return IdentityWork(IdentityEmail(id, type, recipient, token, purpose))
    }
}

private sealed interface EmailWork
private data class IdentityWork(val value: IdentityEmail) : EmailWork
private data class AnnouncementWork(val value: AnnouncementEmail) : EmailWork

private const val PUBLISH_CONFIRM_TIMEOUT_MILLIS = 5_000L
private const val GCM_TAG_BITS = 128
