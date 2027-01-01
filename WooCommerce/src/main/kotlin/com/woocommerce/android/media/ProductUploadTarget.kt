package com.woocommerce.android.media

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

// Local site ID, not SiteModel: upload data travels in notification extras and SiteModel holds credentials
@Parcelize
data class ProductUploadTarget(val localSiteId: Int, val productId: Long) : Parcelable
