package com.woocommerce.android.ui.woopos.root

import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS

internal object WooPosEntryRules {
    interface Owner {
        val isProtected: Boolean
        fun canExit(): Boolean
        suspend fun exit(): Boolean
    }

    enum class Exit { BLOCKED, FINISH, FINISH_AND_OPEN_MAIN }

    suspend fun keepsPOS(owner: Owner?, shouldReopenPOS: WooPosShouldReopenPOS): Boolean =
        owner?.isProtected ?: shouldReopenPOS()

    suspend fun canLeavePOS(owner: Owner?, shouldReopenPOS: WooPosShouldReopenPOS): Boolean = when {
        owner == null -> !shouldReopenPOS()
        !owner.isProtected -> true
        !owner.canExit() -> false
        else -> owner.exit()
    }

    fun exitPlan(isTaskRoot: Boolean, pinned: Boolean, returnToMain: Boolean): Exit = when {
        isTaskRoot && pinned -> Exit.BLOCKED
        isTaskRoot && returnToMain -> Exit.FINISH_AND_OPEN_MAIN
        else -> Exit.FINISH
    }
}
