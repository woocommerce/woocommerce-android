package com.woocommerce.android.ui.woopos.common.composeui.component

sealed interface WooPosModalHeader {
    val title: String

    data class Title(override val title: String) : WooPosModalHeader

    data class StepTitle(override val title: String) : WooPosModalHeader

    data class Close(val close: Action, override val title: String) : WooPosModalHeader

    data class Back(val back: Action, override val title: String) : WooPosModalHeader

    data class BackAndClose(val back: Action, val close: Action, override val title: String) : WooPosModalHeader

    data class Action(val onClick: () -> Unit, val enabled: Boolean = true)
}

internal fun WooPosModalHeader.onSystemBack(onDismissRequest: () -> Unit) {
    when (this) {
        is WooPosModalHeader.Title,
        is WooPosModalHeader.StepTitle,
        is WooPosModalHeader.Close -> onDismissRequest()
        is WooPosModalHeader.Back -> if (back.enabled) back.onClick()
        is WooPosModalHeader.BackAndClose -> if (back.enabled) back.onClick()
    }
}
