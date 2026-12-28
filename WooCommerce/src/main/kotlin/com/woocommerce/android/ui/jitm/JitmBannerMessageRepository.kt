package com.woocommerce.android.ui.jitm

import com.woocommerce.android.tools.SelectedSite
import dagger.Reusable
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.network.rest.wpcom.wc.jitm.JITMApiResponse
import javax.inject.Inject

@Reusable
class JitmBannerMessageRepository @Inject constructor(
    private val selectedSite: SelectedSite,
    private val jitmStoreInMemoryCache: JitmStoreInMemoryCache,
) {
    suspend fun getMessagesForPath(messagePath: String): List<JITMApiResponse> {
        return if (isJetpackConnected()) {
            jitmStoreInMemoryCache.getMessagesForPath(messagePath)
        } else {
            emptyList()
        }
    }

    suspend fun dismissMessage(
        messagePath: String,
        jitmId: String,
        featureClass: String
    ): WooResult<Boolean> {
        return if (isJetpackConnected()) {
            jitmStoreInMemoryCache.dismissJitmMessage(messagePath, jitmId, featureClass)
        } else {
            WooResult(true)
        }
    }

    fun onCtaClicked(messagePath: String) {
        if (isJetpackConnected()) {
            jitmStoreInMemoryCache.onCtaClicked(messagePath)
        }
    }

    private fun isJetpackConnected() = selectedSite.getIfExists()?.isJetpackConnected == true
}
