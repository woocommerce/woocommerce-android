package com.woocommerce.android.ui.woopos.common.composeui.component

sealed interface WooPosModalHeader {
    data object None : WooPosModalHeader

    data class Shown(
        val title: String?,
        val buttons: Buttons,
        val reserveSpaceFor: List<Reserved> = emptyList(),
    ) : WooPosModalHeader

    sealed interface Buttons {
        data object None : Buttons
        data class Close(val close: Action) : Buttons
        data class BackAndClose(val back: Action, val close: Action) : Buttons
    }

    data class Action(val onClick: () -> Unit, val enabled: Boolean = true)

    data class Reserved(val title: String, val buttons: ReservedButtons)

    enum class ReservedButtons { CLOSE, BACK_AND_CLOSE }
}

internal fun WooPosModalHeader.onSystemBack(onDismissRequest: () -> Unit) {
    val buttons = when (this) {
        WooPosModalHeader.None -> WooPosModalHeader.Buttons.None
        is WooPosModalHeader.Shown -> buttons
    }
    when (buttons) {
        WooPosModalHeader.Buttons.None,
        is WooPosModalHeader.Buttons.Close -> onDismissRequest()
        is WooPosModalHeader.Buttons.BackAndClose -> if (buttons.back.enabled) buttons.back.onClick()
    }
}

internal fun WooPosModalHeader.orNoneWhenEmpty(): WooPosModalHeader = when (this) {
    WooPosModalHeader.None -> this
    is WooPosModalHeader.Shown -> {
        val isEmpty = title == null && buttons == WooPosModalHeader.Buttons.None && reserveSpaceFor.isEmpty()
        if (isEmpty) WooPosModalHeader.None else this
    }
}
