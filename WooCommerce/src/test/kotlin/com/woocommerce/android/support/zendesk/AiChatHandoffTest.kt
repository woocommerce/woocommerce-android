package com.woocommerce.android.support.zendesk

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class AiChatHandoffTest {
    @Test
    fun `given delayed consent and a retry, when building each ticket, then sign at submission time`() {
        // GIVEN
        var now = 1800000000L - 20 * 60
        AiChatHandoff.Signer(CHAT_ID, PROOF_FIELD_ID, { now }) { SESSION_ID }.use { signer ->
            val handoff = requireNotNull(signer.handoff)

            // WHEN
            now += 20 * 60
            val direct = handoff.proofField()
            now++
            val form = AiChatHandoff(handoff.chatId, handoff.handle).proofField()

            // THEN
            assertThat(direct?.id).isEqualTo(PROOF_FIELD_ID)
            assertThat(direct?.valueString).isEqualTo(
                "v1.1800000000.7a9495ae24e3411fc4e33a0003bf895101bd446cce6f27ce3ad99b31b01102df"
            )
            assertThat(form?.valueString).isEqualTo(
                "v1.1800000001.e43c0d54bd895a73e547851621ece503b8df6ef0f4e94d142a733147104bb5d8"
            )
        }
    }

    @Test
    fun `given a stale handoff, when the same chat reopens, then only the new handle can sign`() {
        // GIVEN
        val previous = AiChatHandoff.Signer(CHAT_ID, PROOF_FIELD_ID) { SESSION_ID }.use {
            requireNotNull(it.handoff)
        }

        // WHEN
        AiChatHandoff.Signer(CHAT_ID, PROOF_FIELD_ID) { SESSION_ID }.use { signer ->
            val current = requireNotNull(signer.handoff)
            val otherChat = AiChatHandoff(CHAT_ID + 1L, current.handle)

            // THEN
            assertThat(current.proofField()).isNotNull()
            assertThat(otherChat.proofField()).isNull()
            assertThat(previous.proofField()).isNull()
            assertThat(previous.chatId).isEqualTo(CHAT_ID)
        }
    }

    @Test
    fun `given a disabled or colliding field ID, when escalating, then the proof field is omitted`() {
        listOf(0L, TicketCustomField.aiChatId).forEach { fieldId ->
            AiChatHandoff.Signer(CHAT_ID, fieldId) { SESSION_ID }.use {
                assertThat(requireNotNull(it.handoff).proofField()).isNull()
            }
        }
    }

    @Test
    fun `given missing or invalid identifiers, when escalating, then no proof is sent`() {
        listOf(null, 0L).forEach { chatId ->
            AiChatHandoff.Signer(chatId, PROOF_FIELD_ID) { SESSION_ID }.use {
                assertThat(it.handoff).isNull()
            }
        }
        listOf(null, "", "bad-session", "00000000-0000-0000-0000-000000000000").forEach { session ->
            AiChatHandoff.Signer(CHAT_ID, PROOF_FIELD_ID) { session }.use {
                assertThat(it.handoff?.chatId).isEqualTo(CHAT_ID)
                assertThat(it.handoff?.proofField()).isNull()
            }
        }
    }

    private companion object {
        const val CHAT_ID = 12345L
        const val PROOF_FIELD_ID = 42L
        const val SESSION_ID = "12345678-1234-4567-89ab-123456789abc"
    }
}
