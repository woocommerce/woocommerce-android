package com.woocommerce.android.network

import com.woocommerce.android.tools.SelectedSite
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError

class StoreConnectionErrorMonitorTest {
    private val selectedSite: SelectedSite = mock()
    private val sut = StoreConnectionErrorMonitor(selectedSite)

    private fun site(id: Long) = SiteModel().apply { siteId = id }

    private fun applicationPasswordsSite(localId: Int) = SiteModel().apply {
        id = localId
        origin = SiteModel.ORIGIN_WPAPI
    }

    private fun rejectionError(message: String? = null, code: String? = "custom_plugin_code") = WPAPINetworkError(
        BaseNetworkError(GenericErrorType.UNKNOWN).apply { this.message = message },
        code,
        isApplicationPasswordRejected = true,
    )

    @Test
    fun `when invalid signature is detected, then expose the affected site id`() {
        sut.onInvalidSignatureDetected(site(123L))

        assertThat(sut.invalidSignatureDetected.value).isEqualTo(123L)
    }

    @Test
    fun `given affected site, when a request to it succeeds, then clear the state`() {
        sut.onInvalidSignatureDetected(site(123L))

        sut.onSuccessfulConnection(site(123L))

        assertThat(sut.invalidSignatureDetected.value).isNull()
    }

    @Test
    fun `given affected site, when a request to a different site succeeds, then keep the state`() {
        sut.onInvalidSignatureDetected(site(123L))

        sut.onSuccessfulConnection(site(456L))

        assertThat(sut.invalidSignatureDetected.value).isEqualTo(123L)
    }

    @Test
    fun `given selected site is affected, when checking selected site, then return true`() {
        whenever(selectedSite.getOrNull()).thenReturn(site(123L))
        sut.onInvalidSignatureDetected(site(123L))

        assertThat(sut.isDetectedForSelectedSite()).isTrue()
    }

    @Test
    fun `given a different site is affected, when checking selected site, then return false`() {
        whenever(selectedSite.getOrNull()).thenReturn(site(123L))
        sut.onInvalidSignatureDetected(site(456L))

        assertThat(sut.isDetectedForSelectedSite()).isFalse()
    }

    @Test
    fun `when application password is rejected, then expose the local site with the sanitized message and code`() {
        val site = applicationPasswordsSite(localId = 7)

        sut.onApplicationPasswordRejected(site, rejectionError(message = "<p>Blocked by <b>plugin</b></p>"))

        assertThat(sut.applicationPasswordRejected.value).isEqualTo(
            StoreConnectionErrorMonitor.ApplicationPasswordRejection(
                localSiteId = 7,
                serverMessage = "Blocked by plugin",
                apiErrorCode = "custom_plugin_code",
            )
        )
    }

    @Test
    fun `given a message made only of markup, when application password is rejected, then drop the message`() {
        sut.onApplicationPasswordRejected(applicationPasswordsSite(localId = 7), rejectionError(message = "<br/>"))

        assertThat(sut.applicationPasswordRejected.value?.serverMessage).isNull()
    }

    @Test
    fun `given a message made only of a non-breaking space, when application password is rejected, then drop it`() {
        val site = applicationPasswordsSite(localId = 7)

        sut.onApplicationPasswordRejected(site, rejectionError(message = "<p>&nbsp;</p>"))

        assertThat(sut.applicationPasswordRejected.value?.serverMessage).isNull()
    }

    @Test
    fun `given a very long message, when application password is rejected, then cut it to 240 characters`() {
        val longMessage = "a".repeat(500)

        sut.onApplicationPasswordRejected(applicationPasswordsSite(localId = 7), rejectionError(message = longMessage))

        assertThat(sut.applicationPasswordRejected.value?.serverMessage).isEqualTo("a".repeat(240) + "…")
    }

    @Test
    fun `given selected application passwords site is rejected, when checking selected site, then return true`() {
        val site = applicationPasswordsSite(localId = 7)
        whenever(selectedSite.getOrNull()).thenReturn(site)

        sut.onApplicationPasswordRejected(site, rejectionError())

        assertThat(sut.isDetectedForSelectedSite()).isTrue()
    }

    @Test
    fun `given a different site is rejected, when checking selected site, then return false`() {
        whenever(selectedSite.getOrNull()).thenReturn(applicationPasswordsSite(localId = 7))

        sut.onApplicationPasswordRejected(applicationPasswordsSite(localId = 8), rejectionError())

        assertThat(sut.isDetectedForSelectedSite()).isFalse()
    }

    @Test
    fun `given rejected application password site, when a request to it succeeds, then clear the rejection`() {
        val site = applicationPasswordsSite(localId = 7)
        sut.onApplicationPasswordRejected(site, rejectionError())

        sut.onSuccessfulConnection(site)

        assertThat(sut.applicationPasswordRejected.value).isNull()
    }
}
