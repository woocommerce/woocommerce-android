package com.woocommerce.android.ui.woopos.common.composeui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode

@Composable
fun rememberVisibleAfterAppearing(): Boolean {
    val isPreview = LocalInspectionMode.current
    var isVisible by rememberSaveable { mutableStateOf(isPreview) }
    LaunchedEffect(Unit) { isVisible = true }
    return isVisible
}
