package com.woocommerce.android.support.zendesk

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import zendesk.support.CustomField
import java.security.GeneralSecurityException
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Parcelize
class AiChatHandoff private constructor(val chatId: Long, private val proof: String?) : Parcelable {
    fun proofField(fieldId: Long = TicketCustomField.aiChatProof): CustomField? {
        if (proof == null || fieldId <= 0 || fieldId == TicketCustomField.aiChatId) return null
        return CustomField(fieldId, proof)
    }

    companion object {
        private val SESSION_ID = Regex(
            "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}",
            RegexOption.IGNORE_CASE
        )

        fun create(chatId: Long?, sessionId: String?, unixSeconds: Long = Instant.now().epochSecond): AiChatHandoff? {
            if (chatId == null || chatId <= 0) return null
            if (sessionId == null || !SESSION_ID.matches(sessionId)) return AiChatHandoff(chatId, null)

            // Sign before opening the form so the session key never crosses the activity boundary.
            val proof = try {
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(sessionId.toByteArray(), mac.algorithm))
                val message = "woo-handoff:v1:$chatId:$unixSeconds"
                val signature = mac.doFinal(message.toByteArray()).toHexString()
                "v1.$unixSeconds.$signature"
            } catch (_: GeneralSecurityException) {
                // Losing an optional field must never prevent contacting support.
                null
            }
            return AiChatHandoff(chatId, proof)
        }
    }
}
