package br.com.ajadigital.email.architecturefixtures.adapters.`in`.workers

import org.springframework.amqp.rabbit.annotation.RabbitListener

class PlacedWorkerFixture {
    @RabbitListener(queues = ["fixture"])
    fun consume() = Unit
}
