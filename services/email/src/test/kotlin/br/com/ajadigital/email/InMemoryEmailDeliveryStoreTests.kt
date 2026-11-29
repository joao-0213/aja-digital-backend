package br.com.ajadigital.email

import org.junit.jupiter.api.Test

class InMemoryEmailDeliveryStoreTests {
    @Test
    fun `store obeys shared delivery contract`() {
        EmailDeliveryStoreContract.verify(InMemoryEmailDeliveryStore())
    }
}
