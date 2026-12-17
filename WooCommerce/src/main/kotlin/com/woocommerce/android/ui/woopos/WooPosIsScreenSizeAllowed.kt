package com.woocommerce.android.ui.woopos

import android.content.Context
import androidx.compose.ui.unit.dp
import com.woocommerce.android.ui.woopos.util.WooPosScreenSizeUtils
import com.woocommerce.android.ui.woopos.util.ext.getPhysicalScreenSizeDp
import javax.inject.Inject

class WooPosIsScreenSizeAllowed @Inject constructor(
    private val context: Context,
) {
    operator fun invoke(): Boolean {
        val size = context.getPhysicalScreenSizeDp()
        return WooPosScreenSizeUtils.isTabletSize(size.shortSide.dp, size.longSide.dp)
    }
}
