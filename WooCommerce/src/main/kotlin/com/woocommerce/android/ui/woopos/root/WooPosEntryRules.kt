package com.woocommerce.android.ui.woopos.root

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS

internal object WooPosEntryRules {
    interface Owner {
        val isProtected: Boolean
        val isPaymentInProgress: Boolean
        fun canRequestExit(): Boolean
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

    private fun Owner.canConfirmExit() = canRequestExit() && !isPaymentInProgress

    class PendingEntry(private val owner: Owner) {
        class Request(val intent: Intent, val resumeReceiver: ((Boolean) -> Unit)?)

        private var pending by mutableStateOf<Request?>(null)
        private var approving: Request? = null
        val target get() = pending?.intent

        fun request(intent: Intent, resumeReceiver: ((Boolean) -> Unit)? = null): Boolean {
            if (pending != null || approving != null) return false
            pending = Request(intent, resumeReceiver)
            return true
        }

        fun dismiss() {
            val request = pending ?: approving
            pending = null
            approving = null
            request?.resumeReceiver?.invoke(false)
        }

        fun confirm(
            requestApproval: (WooPosApprovalAction, () -> Unit, () -> Unit) -> Unit,
            onApproved: (Request) -> Unit,
        ) {
            val request = pending ?: return
            if (!owner.canConfirmExit()) return dismiss()
            pending = null
            approving = request
            requestApproval(WooPosApprovalAction.Exit, ::dismiss) {
                if (approving === request) {
                    approving = null
                    if (owner.canConfirmExit()) onApproved(request) else request.resumeReceiver?.invoke(false)
                }
            }
        }
    }

    fun exitPlan(isTaskRoot: Boolean, pinned: Boolean, returnToMain: Boolean): Exit = when {
        isTaskRoot && pinned -> Exit.BLOCKED
        isTaskRoot && returnToMain -> Exit.FINISH_AND_OPEN_MAIN
        else -> Exit.FINISH
    }
}
