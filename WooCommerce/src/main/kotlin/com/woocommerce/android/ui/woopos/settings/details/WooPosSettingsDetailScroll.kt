package com.woocommerce.android.ui.woopos.settings.details

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing

/** The gap below the header is inside the scroll area, so the scroll does not clip the first card's shadow. */
@Composable
internal fun Modifier.wooPosSettingsDetailScroll(): Modifier = this
    .fillMaxSize()
    .verticalScroll(rememberScrollState())
    .padding(top = WooPosSpacing.Medium.value)
