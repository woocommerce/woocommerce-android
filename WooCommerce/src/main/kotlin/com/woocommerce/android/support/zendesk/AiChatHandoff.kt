package com.woocommerce.android.support.zendesk

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import zendesk.support.CustomField
import java.lang.ref.WeakReference
import java.security.GeneralSecurityException
import java.time.Instant
import java.util.Collections
import java.util.UUID
import java.util.WeakHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// Only this reference can cross the activity boundary. After process death the ID still works without a proof.
@Parcelize
class AiChatHandoff internal constructor(val chatId: Long, internal val handle: String) : Parcelable {
    private val signer: Signer?
        get() = active[handle]?.get()

    internal fun proof(): String? = signer?.sign(chatId)

    internal fun proofField(): CustomField? {
        val fieldId = signer?.fieldId ?: return null
        if (fieldId <= 0 || fieldId == TicketCustomField.aiChatId) return null
        return proof()?.let { CustomField(fieldId, it) }
    }

    // The originating chat ViewModel owns the signer across rotation, consent and form retries.
    internal class Signer(
        chatId: Long?,
        val fieldId: Long = TicketCustomField.aiChatProof,
        private val now: () -> Long = { Instant.now().epochSecond },
        private val sessionId: () -> String?
    ) : AutoCloseable {
        val handoff = chatId?.takeIf { it > 0 }?.let { AiChatHandoff(it, UUID.randomUUID().toString()) }

        init {
            handoff?.let { active[it.handle] = WeakReference(this) }
        }

        override fun close() {
            handoff?.let { active.remove(it.handle) }
        }

        fun sign(chatId: Long): String? {
            if (chatId != handoff?.chatId) return null
            val session = sessionId()?.takeIf(SESSION_ID::matches) ?: return null
            val timestamp = now()
            return try {
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(session.toByteArray(), mac.algorithm))
                val message = "woo-handoff:v1:$chatId:$timestamp"
                val signature = mac.doFinal(message.toByteArray()).toHexString()
                "v1.$timestamp.$signature"
            } catch (_: GeneralSecurityException) {
                // Losing an optional field must never prevent contacting support.
                null
            }
        }
    }

    private companion object {
        val active = Collections.synchronizedMap(WeakHashMap<String, WeakReference<Signer>>())
        val SESSION_ID = Regex(
            "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}",
            RegexOption.IGNORE_CASE
        )
    }
}
