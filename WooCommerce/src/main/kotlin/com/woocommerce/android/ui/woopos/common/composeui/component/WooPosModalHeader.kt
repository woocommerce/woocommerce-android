package com.woocommerce.android.ui.woopos.common.composeui.component

sealed interface WooPosModalHeader {
    data object None : WooPosModalHeader

    data object InContent : WooPosModalHeader

    data class Title(val title: String) : WooPosModalHeader

    data class StepTitle(val title: String) : WooPosModalHeader

    data class Close(val close: Action, val title: String?) : WooPosModalHeader

    data class Back(val back: Action, val title: String?) : WooPosModalHeader

    data class BackAndClose(val back: Action, val close: Action, val title: String?) : WooPosModalHeader

    data class Action(val onClick: () -> Unit, val enabled: Boolean = true)
}

internal fun WooPosModalHeader.onSystemBack(onDismissRequest: () -> Unit) {
    when (this) {
        WooPosModalHeader.None,
        WooPosModalHeader.InContent,
        is WooPosModalHeader.Title,
        is WooPosModalHeader.StepTitle,
        is WooPosModalHeader.Close -> onDismissRequest()
        is WooPosModalHeader.Back -> if (back.enabled) back.onClick()
        is WooPosModalHeader.BackAndClose -> if (back.enabled) back.onClick()
    }
}
