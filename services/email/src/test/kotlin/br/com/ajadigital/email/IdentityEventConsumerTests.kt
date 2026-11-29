package br.com.ajadigital.email

import br.com.ajadigital.email.delivery.adapters.`in`.workers.IdentityEventConsumer
import br.com.ajadigital.email.delivery.application.usecases.ProcessIdentityEmail
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryAttempt
import br.com.ajadigital.email.delivery.application.ports.out.DeliveryFailure
import br.com.ajadigital.email.delivery.application.ports.out.EmailDeliveryStore
import br.com.ajadigital.email.delivery.application.ports.out.EmailSender
import br.com.ajadigital.email.delivery.application.ports.out.RedriveClaim
import com.rabbitmq.client.Channel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.amqp.core.Message
import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.rabbit.core.ChannelCallback
import org.springframework.amqp.rabbit.core.RabbitTemplate
import tools.jackson.databind.ObjectMapper
import java.io.IOException
import java.lang.reflect.Proxy
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class IdentityEventConsumerTests {
    @Test
    fun `retry is publisher confirmed before the original delivery is acknowledged`() {
        val events = mutableListOf<String>()
        val consumer = consumer(events)

        consumer.consume(message(), channel(events),)

        assertEquals(listOf("confirm-select", "publish", "publisher-confirmed", "ack"), events)
    }

    @Test
    fun `failed retry confirmation leaves the original delivery unacknowledged`() {
        val events = mutableListOf<String>()
        val consumer = consumer(events, failConfirmation = true)

        assertThrows(IOException::class.java) { consumer.consume(message(), channel(events, failConfirmation = true)) }

        assertTrue(events.indexOf("publish") < events.indexOf("publisher-confirmed"))
        assertTrue("ack" !in events)
    }

    private fun consumer(events: MutableList<String>, failConfirmation: Boolean = false): IdentityEventConsumer {
        val rabbit = object : RabbitTemplate() {
            override fun <T> execute(action: ChannelCallback<T>): T = action.doInRabbit(channel(events, failConfirmation))
        }
        val store = object : EmailDeliveryStore {
            override fun begin(eventId: String, eventType: String) = DeliveryAttempt.Send(1)
            override fun setStatus(eventId: String, status: String, error: String?) = Unit
            override fun recordPoison(eventId: String, eventType: String) = Unit
            override fun claimRedrive(eventId: String) = RedriveClaim.NOT_ELIGIBLE
            override fun finishRedrive(eventId: String) = Unit
            override fun releaseRedrive(eventId: String) = Unit
        }
        val sender = object : EmailSender {
            override fun send(eventId: String, recipient: String, token: String, purpose: String) {
                throw DeliveryFailure(ambiguous = false)
            }
        }
        return IdentityEventConsumer(rabbit, ObjectMapper(), ProcessIdentityEmail(store, sender), store, Base64.getEncoder().encodeToString(ByteArray(32) { 7 }))
    }

    private fun channel(events: MutableList<String>, failConfirmation: Boolean = false): Channel = Proxy.newProxyInstance(
        Channel::class.java.classLoader,
        arrayOf(Channel::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "confirmSelect" -> events += "confirm-select"
            "basicPublish" -> events += "publish"
            "waitForConfirmsOrDie" -> {
                events += "publisher-confirmed"
                if (failConfirmation) throw IOException("simulated publisher confirm failure")
            }
            "basicAck" -> events += "ack"
        }
        null
    } as Channel

    private fun message(): Message {
        val eventId = "72e506de-92bc-4ae9-a79f-7b956f7c7a66"
        val eventType = "identity.email-confirmation-requested"
        val key = ByteArray(32) { 7 }
        val nonce = ByteArray(12) { 3 }
        val payload = ObjectMapper().writeValueAsBytes(mapOf("recipient" to "worker@example.test", "token" to "test-token", "purpose" to "email_confirmation"))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD("$eventId|$eventType|1".toByteArray())
        val keyId = MessageDigest.getInstance("SHA-256").digest(key).take(8).joinToString("") { "%02x".format(it) }
        val body = ObjectMapper().writeValueAsBytes(mapOf(
            "id" to eventId,
            "eventType" to eventType,
            "version" to 1,
            "keyId" to keyId,
            "nonce" to Base64.getEncoder().encodeToString(nonce),
            "ciphertext" to Base64.getEncoder().encodeToString(cipher.doFinal(payload)),
        ))
        val properties = MessageProperties().also { it.deliveryTag = 1L }
        return Message(body, properties)
    }
}
