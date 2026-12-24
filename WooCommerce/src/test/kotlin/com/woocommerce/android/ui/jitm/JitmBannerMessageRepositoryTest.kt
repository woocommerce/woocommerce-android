package com.woocommerce.android.ui.jitm

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.network.rest.wpcom.wc.jitm.JITMApiResponse
import org.wordpress.android.fluxc.network.rest.wpcom.wc.jitm.JITMContent
import org.wordpress.android.fluxc.network.rest.wpcom.wc.jitm.JITMCta

@ExperimentalCoroutinesApi
class JitmBannerMessageRepositoryTest : BaseUnitTest() {

    private val selectedSite: SelectedSite = mock()
    private val jitmStoreInMemoryCache: JitmStoreInMemoryCache = mock()

    private val sut = JitmBannerMessageRepository(selectedSite, jitmStoreInMemoryCache)

    @Test
    fun `given jetpack connected site, when getMessagesForPath, then returns cached messages`() = testBlocking {
        val messages = listOf(createJitmMessage())
        whenever(selectedSite.getIfExists()).thenReturn(createJetpackSite())
        whenever(jitmStoreInMemoryCache.getMessagesForPath(MESSAGE_PATH)).thenReturn(messages)

        val result = sut.getMessagesForPath(MESSAGE_PATH)

        assertThat(result).isEqualTo(messages)
    }

    @Test
    fun `given non-jetpack site, when getMessagesForPath, then returns no messages`() = testBlocking {
        whenever(selectedSite.getIfExists()).thenReturn(SiteModel())

        val result = sut.getMessagesForPath(MESSAGE_PATH)

        assertThat(result).isEmpty()
        verifyNoInteractions(jitmStoreInMemoryCache)
    }

    @Test
    fun `given no site, when getMessagesForPath, then returns no messages`() = testBlocking {
        whenever(selectedSite.getIfExists()).thenReturn(null)

        val result = sut.getMessagesForPath(MESSAGE_PATH)

        assertThat(result).isEmpty()
        verifyNoInteractions(jitmStoreInMemoryCache)
    }

    @Test
    fun `given jetpack connected site, when dismissMessage succeeds, then success is returned`() = testBlocking {
        whenever(selectedSite.getIfExists()).thenReturn(createJetpackSite())
        whenever(jitmStoreInMemoryCache.dismissJitmMessage(MESSAGE_PATH, JITM_ID, FEATURE_CLASS))
            .thenReturn(WooResult(true))

        val result = sut.dismissMessage(MESSAGE_PATH, JITM_ID, FEATURE_CLASS)

        assertThat(result.model).isTrue()
    }

    @Test
    fun `given jetpack connected site, when dismissMessage fails, then error is returned unchanged`() = testBlocking {
        val error = WooError(
            type = WooErrorType.API_ERROR,
            original = GenericErrorType.SERVER_ERROR,
            message = "test error",
            apiErrorCode = "rest_invalid_signature"
        )
        whenever(selectedSite.getIfExists()).thenReturn(createJetpackSite())
        whenever(jitmStoreInMemoryCache.dismissJitmMessage(MESSAGE_PATH, JITM_ID, FEATURE_CLASS))
            .thenReturn(WooResult(error))

        val result = sut.dismissMessage(MESSAGE_PATH, JITM_ID, FEATURE_CLASS)

        assertThat(result.error).isEqualTo(error)
    }

    @Test
    fun `given non-jetpack site, when dismissMessage, then no dismiss request is made`() = testBlocking {
        whenever(selectedSite.getIfExists()).thenReturn(SiteModel())

        val result = sut.dismissMessage(MESSAGE_PATH, JITM_ID, FEATURE_CLASS)

        assertThat(result.model).isTrue()
        verifyNoInteractions(jitmStoreInMemoryCache)
    }

    @Test
    fun `given jetpack connected site, when onCtaClicked, then cache is notified`() {
        whenever(selectedSite.getIfExists()).thenReturn(createJetpackSite())

        sut.onCtaClicked(MESSAGE_PATH)

        verify(jitmStoreInMemoryCache).onCtaClicked(MESSAGE_PATH)
    }

    @Test
    fun `given non-jetpack site, when onCtaClicked, then cache is not touched`() {
        whenever(selectedSite.getIfExists()).thenReturn(SiteModel())

        sut.onCtaClicked(MESSAGE_PATH)

        verifyNoInteractions(jitmStoreInMemoryCache)
    }

    private fun createJitmMessage() = JITMApiResponse(
        template = "banner",
        content = JITMContent(
            message = "message",
            description = "description",
            icon = "",
            iconPath = null,
            title = ""
        ),
        cta = JITMCta(message = "Learn more", link = "https://woocommerce.com"),
        timeToLive = 0,
        id = JITM_ID,
        featureClass = FEATURE_CLASS,
        expires = 0L,
        maxDismissal = 1,
        isDismissible = true,
        url = "",
        jitmStatsUrl = "",
        assets = null
    )

    private fun createJetpackSite() = SiteModel().apply {
        origin = SiteModel.ORIGIN_WPCOM_REST
        setIsJetpackConnected(true)
    }

    private companion object {
        const val MESSAGE_PATH = JitmMessagePathsProvider.MY_STORE
        const val JITM_ID = "12345"
        const val FEATURE_CLASS = "woomobile_ipp"
    }
}
