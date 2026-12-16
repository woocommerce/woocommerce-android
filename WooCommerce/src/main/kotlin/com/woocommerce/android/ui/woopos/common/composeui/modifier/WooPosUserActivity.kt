package com.woocommerce.android.ui.woopos.common.composeui.modifier

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.woocommerce.android.ui.compose.component.UserInteractionListener
import com.woocommerce.android.ui.compose.component.reportDialogInput

internal val LocalWooPosUserActivity = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
internal fun Modifier.reportWooPosUserActivity(): Modifier =
    reportDialogInput(UserInteractionListener(LocalWooPosUserActivity.current))
