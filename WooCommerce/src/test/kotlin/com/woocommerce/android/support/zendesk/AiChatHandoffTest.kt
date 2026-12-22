package com.woocommerce.android.support.zendesk

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class AiChatHandoffTest {
    @Test
    fun `given an Odie session, when escalating, then the signed proof matches the server vector`() {
        // WHEN
        val handoff = AiChatHandoff.create(12345L, SESSION_ID, 1800000000L)

        // THEN
        val field = handoff?.proofField(PROOF_FIELD_ID)
        assertThat(field?.id).isEqualTo(PROOF_FIELD_ID)
        assertThat(field?.valueString).isEqualTo(
            "v1.1800000000.7a9495ae24e3411fc4e33a0003bf895101bd446cce6f27ce3ad99b31b01102df"
        )
    }

    @Test
    fun `given a disabled or colliding field ID, when escalating, then the proof field is omitted`() {
        // GIVEN
        val handoff = requireNotNull(AiChatHandoff.create(12345L, SESSION_ID))

        // THEN
        assertThat(handoff.proofField(0L)).isNull()
        assertThat(handoff.proofField(TicketCustomField.aiChatId)).isNull()
    }

    @Test
    fun `given missing or invalid identifiers, when escalating, then no proof is sent`() {
        assertThat(AiChatHandoff.create(null, SESSION_ID)).isNull()
        assertThat(AiChatHandoff.create(0L, SESSION_ID)).isNull()
        listOf(null, "", "bad-session", "00000000-0000-0000-0000-000000000000").forEach { session ->
            val handoff = AiChatHandoff.create(12345L, session)
            assertThat(handoff?.chatId).isEqualTo(12345L)
            assertThat(handoff?.proofField(PROOF_FIELD_ID)).isNull()
        }
    }

    private companion object {
        const val PROOF_FIELD_ID = 42L
        const val SESSION_ID = "12345678-1234-4567-89ab-123456789abc"
    }
}
