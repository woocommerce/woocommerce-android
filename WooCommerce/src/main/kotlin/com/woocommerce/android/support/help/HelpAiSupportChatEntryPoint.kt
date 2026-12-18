package com.woocommerce.android.support.help

object HelpAiSupportChatEntryPoint {
    fun shouldUsePreLoginLaunchMode(hasSelectedSite: Boolean): Boolean = !hasSelectedSite
}
