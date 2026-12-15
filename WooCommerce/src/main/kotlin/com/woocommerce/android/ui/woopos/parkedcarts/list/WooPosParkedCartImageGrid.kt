package com.woocommerce.android.ui.woopos.parkedcarts.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosItemImage
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme

private const val COLUMNS = 2

/**
 * A saved cart's product images, tiled in a 2×2 grid. Tiles fill in order; a null URL shows the product placeholder
 * and cells beyond the URLs given show as empty boxes.
 */
@Composable
fun WooPosParkedCartImageGrid(
    imageUrls: List<String?>,
    modifier: Modifier = Modifier,
) {
    val tiles = imageUrls.take(COLUMNS * COLUMNS)
    val shape = RoundedCornerShape(WooPosCornerRadius.Small.value)
    Column(
        modifier = modifier.padding(WooPosSpacing.XSmall.value),
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.XSmall.value),
    ) {
        repeat(COLUMNS) { row ->
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.XSmall.value),
            ) {
                repeat(COLUMNS) { column ->
                    val tileModifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .clip(shape)
                    val index = row * COLUMNS + column
                    if (index < tiles.size) {
                        WooPosItemImage(
                            imageUrl = tiles[index],
                            modifier = tileModifier,
                            placeholderIcon = ImageVector.vectorResource(R.drawable.ic_inventory_2_24dp),
                            placeholderIconSize = WooPosIconSize.Small.value,
                        )
                    } else {
                        Box(modifier = tileModifier.background(MaterialTheme.colorScheme.surfaceDim))
                    }
                }
            }
        }
    }
}

@WooPosPreview
@Composable
fun WooPosParkedCartImageGridPreview() {
    WooPosTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value)) {
            for (count in 1..4) {
                WooPosParkedCartImageGrid(
                    imageUrls = List(count) { null },
                    modifier = Modifier.size(WooPosComponentSize.Medium.value),
                )
            }
        }
    }
}
