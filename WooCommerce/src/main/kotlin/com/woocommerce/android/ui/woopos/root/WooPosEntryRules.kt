package com.woocommerce.android.ui.woopos.root

import com.woocommerce.android.ui.woopos.roles.lock.WooPosRestorePOS

internal object WooPosEntryRules {
    interface Owner {
        val isProtected: Boolean
        fun canExit(): Boolean
        suspend fun exit(): Boolean
    }

    enum class Exit { BLOCKED, FINISH, FINISH_AND_OPEN_MAIN }

    suspend fun keepsPOS(owner: Owner?, restorePOS: WooPosRestorePOS): Boolean = owner?.isProtected ?: restorePOS()

    suspend fun canLeavePOS(owner: Owner?, restorePOS: WooPosRestorePOS): Boolean = when {
        owner == null -> !restorePOS()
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
