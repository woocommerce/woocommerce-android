package com.woocommerce.android.ui.woopos.root

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS

internal object WooPosEntryRules {
    interface Owner {
        val isProtected: Boolean
        val isPaymentInProgress: Boolean
        fun canExit(): Boolean
        suspend fun exit(): Boolean
    }

    enum class Entry { ADMIT, BLOCK, CONFIRM }

    enum class Exit { BLOCKED, FINISH, FINISH_AND_OPEN_MAIN }

    suspend fun keepsPOS(owner: Owner?, shouldReopenPOS: WooPosShouldReopenPOS): Boolean =
        owner?.isProtected ?: shouldReopenPOS()

    suspend fun entry(
        owner: Owner?,
        shouldReopenPOS: WooPosShouldReopenPOS,
        fromLauncher: Boolean = false,
    ): Entry = when {
        fromLauncher || owner == null -> if (keepsPOS(owner, shouldReopenPOS)) Entry.BLOCK else Entry.ADMIT
        owner.canConfirmExit() -> Entry.CONFIRM
        else -> Entry.BLOCK
    }

    private fun Owner.canConfirmExit() = canExit() && !isPaymentInProgress

    class PendingEntry(private val owner: Owner) {
        var target by mutableStateOf<Intent?>(null)
            private set

        fun request(intent: Intent) {
            if (target == null) target = intent
        }

        fun dismiss() {
            target = null
        }

        suspend fun confirm(): Intent? {
            val intent = target ?: return null
            dismiss()
            return intent.takeIf { owner.canConfirmExit() && owner.exit() }
        }
    }

    fun exitPlan(isTaskRoot: Boolean, pinned: Boolean, returnToMain: Boolean): Exit = when {
        isTaskRoot && pinned -> Exit.BLOCKED
        isTaskRoot && returnToMain -> Exit.FINISH_AND_OPEN_MAIN
        else -> Exit.FINISH
    }
}
