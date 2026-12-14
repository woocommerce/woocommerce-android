package com.woocommerce.android.ui.woopos.common.composeui.component

sealed interface WooPosModalHeader {
    data object None : WooPosModalHeader

    data class Shown(
        val title: String?,
        val close: Action?,
        val back: Action? = null,
        val reserveSpaceFor: List<Reserved> = emptyList(),
    ) : WooPosModalHeader

    data class Action(val onClick: () -> Unit, val enabled: Boolean = true)

    data class Reserved(val title: String, val buttons: ReservedButtons)

    enum class ReservedButtons { CLOSE, BACK_AND_CLOSE }
}

internal fun WooPosModalHeader.onSystemBack(onDismissRequest: () -> Unit) {
    val back = when (this) {
        WooPosModalHeader.None -> null
        is WooPosModalHeader.Shown -> back
    }
    when {
        back == null -> onDismissRequest()
        back.enabled -> back.onClick()
        else -> Unit
    }
}

internal fun WooPosModalHeader.orNoneWhenEmpty(): WooPosModalHeader = when (this) {
    WooPosModalHeader.None -> this
    is WooPosModalHeader.Shown -> when {
        title == null && close == null && back == null && reserveSpaceFor.isEmpty() -> WooPosModalHeader.None
        else -> this
    }
}
