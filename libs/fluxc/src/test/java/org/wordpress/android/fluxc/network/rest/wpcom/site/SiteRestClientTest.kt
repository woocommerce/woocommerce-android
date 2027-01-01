package org.wordpress.android.fluxc.network.rest.wpcom.site

import com.android.volley.NoConnectionError
import com.android.volley.RequestQueue
import com.android.volley.VolleyError
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.KArgumentCaptor
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.UserAgent
import org.wordpress.android.fluxc.network.discovery.DiscoveryWPAPIRestClient
import org.wordpress.android.fluxc.network.discovery.RootWPAPIRestResponse
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComGsonNetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder.Response
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder.Response.Success
import org.wordpress.android.fluxc.network.rest.wpcom.auth.AccessToken
import org.wordpress.android.fluxc.network.rest.wpcom.jetpacktunnel.JetpackTunnelGsonRequestBuilder
import org.wordpress.android.fluxc.network.rest.wpcom.jetpacktunnel.JetpackTunnelGsonRequestBuilder.JetpackResponse
import org.wordpress.android.fluxc.network.rest.wpcom.site.SiteWPComRestResponse.SitesResponse
import org.wordpress.android.fluxc.store.SiteStore.ConnectSiteInfoPayload
import org.wordpress.android.fluxc.store.SiteStore.SiteErrorType
import org.wordpress.android.fluxc.store.SiteStore.SiteFilter.WPCOM
import org.wordpress.android.fluxc.test
import org.wordpress.android.fluxc.tools.initCoroutineEngine
import org.wordpress.android.fluxc.utils.ErrorUtils.OnUnexpectedError
import org.wordpress.android.fluxc.utils.HttpsUrlNormalizer
import org.wordpress.android.util.UrlUtils
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateNotYetValidException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.assertNotNull

@Suppress("UnitTestNamingRule")
@RunWith(RobolectricTestRunner::class)
class SiteRestClientTest {
    private val dispatcher: Dispatcher = mock()

    private val wpComGsonRequestBuilder: WPComGsonRequestBuilder = mock()

    private val jetpackTunnelGsonRequestBuilder: JetpackTunnelGsonRequestBuilder = mock()

    private val discoveryWPAPIRestClient: DiscoveryWPAPIRestClient = mock()

    private val requestQueue: RequestQueue = mock()

    private val accessToken: AccessToken = mock()

    private val userAgent: UserAgent = mock()

    private lateinit var urlCaptor: KArgumentCaptor<String>
    private lateinit var paramsCaptor: KArgumentCaptor<Map<String, String>>
    private lateinit var restClient: SiteRestClient

    private val siteId: Long = 12
    private val site = SiteModel().apply {
        siteId = this@SiteRestClientTest.siteId
        setIsJetpackConnected(true)
    }

    @Before
    fun setUp() {
        urlCaptor = argumentCaptor()
        paramsCaptor = argumentCaptor()
        restClient = SiteRestClient(
            appContext = null,
            dispatcher = dispatcher,
            requestQueue = requestQueue,
            wpComGsonRequestBuilder = wpComGsonRequestBuilder,
            jetpackTunnelGsonRequestBuilder = jetpackTunnelGsonRequestBuilder,
            coroutineEngine = initCoroutineEngine(),
            discoveryWPAPIRestClient = discoveryWPAPIRestClient,
            httpsUrlNormalizer = HttpsUrlNormalizer(),
            accessToken = accessToken,
            userAgent = userAgent
        )
    }

    @Test
    fun `returns fetched site`() = test {
        val response = SiteWPComRestResponse()
        response.ID = siteId
        val name = "Updated name"
        response.name = name
        response.URL = "site.com"

        initSiteResponse(response)

        val responseModel = restClient.fetchSite(site)
        assertThat(responseModel.name).isEqualTo(name)
        assertThat(responseModel.siteId).isEqualTo(siteId)
        assertThat(urlCaptor.lastValue)
            .isEqualTo("https://public-api.wordpress.com/rest/v1.1/sites/12")
        assertThat(paramsCaptor.lastValue).isEqualTo(mapOf("fields" to SiteRestClient.SITE_FIELDS))
    }

    @Test
    fun `given WPCom response advertises HTTP, when fetching site, then normalize fields and require configuration`() =
        test {
            val response = SiteWPComRestResponse().apply {
                ID = siteId
                name = "Store"
                URL = "http://site.example/store"
                options = SiteWPComRestResponse.Options().apply {
                    admin_url = "http://site.example/store/wp-admin/"
                    login_url = "http://site.example/store/wp-login.php"
                }
            }
            initSiteResponse(response)

            val responseModel = restClient.fetchSite(site)

            assertThat(responseModel.url).isEqualTo("https://site.example/store")
            assertThat(responseModel.adminUrl).isEqualTo("https://site.example/store/wp-admin/")
            assertThat(responseModel.loginUrl).isEqualTo("https://site.example/store/wp-login.php")
            assertThat(responseModel.httpsConfigurationState)
                .isEqualTo(SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS)
        }

    @Test
    fun `fetchSite returns error when API call fails`() = test {
        val errorMessage = "message"
        initSiteResponse(
            error = WPComGsonNetworkError(
                BaseNetworkError(
                    GenericErrorType.NETWORK_ERROR,
                    errorMessage,
                    VolleyError(errorMessage)
                )
            )
        )
        val errorResponse = restClient.fetchSite(site)

        assertNotNull(errorResponse.error)
        assertThat(errorResponse.error.type).isEqualTo(GenericErrorType.NETWORK_ERROR)
        assertThat(errorResponse.error.message).isEqualTo(errorMessage)
    }

    @Test
    fun `given malformed successful site response, when fetching site, then return parse error`() = test {
        initSiteResponse(
            SiteWPComRestResponse().apply {
                ID = siteId
                name = "Updated name"
            }
        )

        val errorResponse = restClient.fetchSite(site)

        assertNotNull(errorResponse.error)
        assertThat(errorResponse.error.type).isEqualTo(GenericErrorType.PARSE_ERROR)
        assertParseErrorReported("https://public-api.wordpress.com/rest/v1.1/sites/12")
    }

    @Test
    fun `returns fetched sites using filter`() = test {
        val response = SiteWPComRestResponse()
        response.ID = siteId
        val name = "Updated name"
        response.name = name
        response.URL = "site.com"

        val sitesResponse = SitesResponse()
        sitesResponse.sites = listOf(response)

        initSitesResponse(data = sitesResponse)
        initSitesFeaturesResponse(data = SitesFeaturesRestResponse(emptyMap()))

        val responseModel = restClient.fetchSites(listOf(WPCOM), false)
        assertThat(responseModel.sites).hasSize(1)
        assertThat(responseModel.sites[0].name).isEqualTo(name)
        assertThat(responseModel.sites[0].siteId).isEqualTo(siteId)

        assertThat(urlCaptor.firstValue)
            .isEqualTo("https://public-api.wordpress.com/rest/v1.2/me/sites/")
        assertThat(urlCaptor.lastValue)
            .isEqualTo("https://public-api.wordpress.com/rest/v1.1/me/sites/features/")
        assertThat(paramsCaptor.firstValue).isEqualTo(
            mapOf(
                "filters" to "wpcom",
                "fields" to SiteRestClient.SITE_FIELDS
            )
        )
    }

    @Test
    fun `returns fetched sites when not filtering`() = test {
        val response = SiteWPComRestResponse()
        response.ID = siteId
        val name = "Updated name"
        response.name = name
        response.URL = "site.com"

        val sitesResponse = SitesResponse()
        sitesResponse.sites = listOf(response)

        initSitesResponse(data = sitesResponse)

        val responseModel = restClient.fetchSites(emptyList(), false)
        assertThat(responseModel.sites).hasSize(1)
        assertThat(responseModel.sites[0].name).isEqualTo(name)
        assertThat(responseModel.sites[0].siteId).isEqualTo(siteId)

        assertThat(urlCaptor.firstValue)
            .isEqualTo("https://public-api.wordpress.com/rest/v1.1/me/sites/")
        assertThat(paramsCaptor.firstValue).isEqualTo(mapOf("fields" to SiteRestClient.SITE_FIELDS))
    }

    @Test
    fun `fetched sites can filter JP connected package sites`() = test {
        val response = SiteWPComRestResponse()
        response.ID = siteId
        val name = "Updated name"
        response.name = name
        response.URL = "site.com"
        response.jetpack = false
        response.jetpack_connection = true

        val sitesResponse = SitesResponse()
        sitesResponse.sites = listOf(response)

        initRootEndpointResponse()
        initSitesResponse(data = sitesResponse)
        initSitesFeaturesResponse(data = SitesFeaturesRestResponse(features = emptyMap()))

        val responseModel = restClient.fetchSites(listOf(WPCOM), true)

        assertThat(responseModel.sites).hasSize(0)
    }

    @Test
    fun `fetchSites returns error when API call fails`() = test {
        val errorMessage = "message"
        initSitesResponse(
            error = WPComGsonNetworkError(
                BaseNetworkError(
                    GenericErrorType.NETWORK_ERROR,
                    errorMessage,
                    VolleyError(errorMessage)
                )
            )
        )
        val errorResponse = restClient.fetchSites(listOf(), false)

        assertNotNull(errorResponse.error)
        assertThat(errorResponse.error.type).isEqualTo(GenericErrorType.NETWORK_ERROR)
        assertThat(errorResponse.error.message).isEqualTo(errorMessage)
    }

    @Test
    fun `given malformed successful sites response, when fetching sites, then return parse error`() = test {
        val sitesResponse = SitesResponse()
        sitesResponse.sites = listOf(
            SiteWPComRestResponse().apply {
                ID = siteId
                name = "Updated name"
            }
        )

        initSitesResponse(data = sitesResponse)

        val errorResponse = restClient.fetchSites(emptyList(), false)

        assertNotNull(errorResponse.error)
        assertThat(errorResponse.error.type).isEqualTo(GenericErrorType.PARSE_ERROR)
        assertParseErrorReported("https://public-api.wordpress.com/rest/v1.1/me/sites/")
    }

    @Test
    fun `given a suspended WPCom website, when fetching site info, then return correct error`() = test {
        val urlUtilsMock = mockStatic(UrlUtils::class.java)
        try {
            whenever(UrlUtils.addUrlSchemeIfNeeded(any(), any())).thenAnswer { it.arguments[0] as String }
            val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.INVALID_RESPONSE, "")).apply {
                apiError = "connection_disabled"
            }
            initGetResponse(ConnectSiteInfoResponse::class.java, null, error)

            val result = restClient.fetchConnectSiteInfoSync("test.com", discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.WPCOM_SITE_SUSPENDED)
            assertThat(result.error!!.message).isNotNull
            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        } finally {
            urlUtilsMock.close()
        }
    }

    @Test
    fun `given malformed URL, when fetching site info, then return invalid site error`() = test {
        val urlUtilsMock = mockStatic(UrlUtils::class.java)
        try {
            whenever(UrlUtils.addUrlSchemeIfNeeded(any(), any())).thenReturn("https://[")

            val result = restClient.fetchConnectSiteInfoSync("https://[")

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.INVALID_SITE)
            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        } finally {
            urlUtilsMock.close()
        }
    }

    @Test
    fun `given HTTP login address, when fetching site info, then send and return only HTTPS`() = test {
        initGetResponse(
            ConnectSiteInfoResponse::class.java,
            ConnectSiteInfoResponse().apply {
                exists = true
                isWordPress = true
                urlAfterRedirects = "http://test.com/redirected"
            }
        )

        val result = restClient.fetchConnectSiteInfoSync("http://test.com")

        assertThat(paramsCaptor.lastValue["url"]).isEqualTo("https://test.com")
        assertThat(result.url).isEqualTo("https://test.com")
        assertThat(result.urlAfterRedirects).isEqualTo("https://test.com/redirected")
        assertThat(result.wasUrlNormalizedToHttps).isTrue()
    }

    @Test
    fun `given scheme-less login address with port, when fetching site info, then send and return HTTPS`() = test {
        initGetResponse(
            ConnectSiteInfoResponse::class.java,
            ConnectSiteInfoResponse().apply {
                exists = true
                isWordPress = true
            }
        )

        val result = restClient.fetchConnectSiteInfoSync("staging.mystore.com:8443")

        assertThat(paramsCaptor.lastValue["url"]).isEqualTo("https://staging.mystore.com:8443")
        assertThat(result.url).isEqualTo("https://staging.mystore.com:8443")
        assertThat(result.wasUrlNormalizedToHttps).isFalse()
    }

    @Test
    fun `given HTTP store address, when fetching site connection, then request the connection route with HTTPS url`() =
        test {
            initGetResponse(ConnectSiteConnectionResponse::class.java, ConnectSiteConnectionResponse(true))

            val result = restClient.fetchConnectSiteConnectionSync("http://test.com")

            assertThat(urlCaptor.lastValue)
                .isEqualTo("https://public-api.wordpress.com/rest/v1.1/connect/site-info/connection/")
            assertThat(paramsCaptor.lastValue).isEqualTo(mapOf("url" to "https://test.com"))
            assertThat(result.url).isEqualTo("https://test.com")
        }

    @Test
    fun `given connected store, when fetching site connection, then return connected`() = test {
        initGetResponse(ConnectSiteConnectionResponse::class.java, ConnectSiteConnectionResponse(true))

        val result = restClient.fetchConnectSiteConnectionSync("test.com")

        assertThat(result.error).isNull()
        assertThat(result.isJetpackConnected).isTrue()
    }

    @Test
    fun `given store not connected, when fetching site connection, then return not connected`() = test {
        initGetResponse(ConnectSiteConnectionResponse::class.java, ConnectSiteConnectionResponse(false))

        val result = restClient.fetchConnectSiteConnectionSync("test.com")

        assertThat(result.error).isNull()
        assertThat(result.isJetpackConnected).isFalse()
    }

    @Test
    fun `given network error, when fetching site connection, then return invalid site error`() = test {
        val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.NOT_FOUND, "not found"))
        initGetResponse(ConnectSiteConnectionResponse::class.java, null, error)

        val result = restClient.fetchConnectSiteConnectionSync("test.com")

        assertThat(result.error).isNotNull
        assertThat(result.error!!.type).isEqualTo(SiteErrorType.INVALID_SITE)
        assertThat(result.error!!.message).contains("not found")
        assertThat(result.isJetpackConnected).isFalse()
    }

    @Test
    fun `given malformed URL, when fetching site connection, then return invalid site error without a request`() =
        test {
            val urlUtilsMock = mockStatic(UrlUtils::class.java)
            try {
                whenever(UrlUtils.addUrlSchemeIfNeeded(any(), any())).thenReturn("https://[")

                val result = restClient.fetchConnectSiteConnectionSync("https://[")

                assertThat(result.error).isNotNull
                assertThat(result.error!!.type).isEqualTo(SiteErrorType.INVALID_SITE)
                verifyNoInteractions(wpComGsonRequestBuilder)
            } finally {
                urlUtilsMock.close()
            }
        }

    @Test
    fun `given ordinary site info error, when fetching site info, then WP API discovery state is attached`() = test {
        val urlUtilsMock = mockStatic(UrlUtils::class.java)
        try {
            whenever(UrlUtils.addUrlSchemeIfNeeded(any(), any())).thenAnswer { it.arguments[0] as String }
            val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.INVALID_RESPONSE, "origin failed")).apply {
                apiError = "origin_failed"
            }
            initGetResponse(ConnectSiteInfoResponse::class.java, null, error)

            val result = restClient.fetchConnectSiteInfoSync("test.com", discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.INVALID_SITE)
            assertThat(result.error!!.message).contains("origin failed")
            assertThat(result.error!!.wpApiDiscovery).isNotNull
            assertThat(result.error!!.wpApiDiscovery!!.connectSiteInfoApiError).isEqualTo("origin_failed")
        } finally {
            urlUtilsMock.close()
        }
    }

    @Test
    fun `given follow redirects failed certificate error, when fetching site info, then return remote certificate error`() =
        test {
            val error = WPComGsonNetworkError(
                BaseNetworkError(
                    GenericErrorType.INVALID_RESPONSE,
                    "cURL error 60: SSL certificate problem: certificate has expired"
                )
            ).apply {
                apiError = "follow_redirects_failed"
            }

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.REMOTE_SITE_CERTIFICATE_ERROR)
            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        }

    @Test
    fun `given follow redirects failed non-certificate error, when fetching site info, then return invalid site error`() =
        test {
            val error = WPComGsonNetworkError(
                BaseNetworkError(
                    GenericErrorType.INVALID_RESPONSE,
                    "follow_redirects_failed: exceeded maximum number of redirects"
                )
            ).apply {
                apiError = "follow_redirects_failed"
            }

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.INVALID_SITE)
            assertThat(result.error!!.wpApiDiscovery).isNotNull
            assertThat(result.error!!.wpApiDiscovery!!.connectSiteInfoApiError).isEqualTo("follow_redirects_failed")
        }

    @Test
    fun `given follow redirects failed timeout, when fetching site info, then WP API discovery state is attached`() =
        test {
            val error = WPComGsonNetworkError(
                BaseNetworkError(
                    GenericErrorType.INVALID_RESPONSE,
                    "cURL error 28: Operation timed out"
                )
            ).apply {
                apiError = "follow_redirects_failed"
            }

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.INVALID_SITE)
            assertThat(result.error!!.wpApiDiscovery).isNotNull
            assertThat(result.error!!.wpApiDiscovery!!.connectSiteInfoApiError).isEqualTo("follow_redirects_failed")
        }

    @Test
    fun `given eligible site info error and successful probe, when fetching site info, then WP API base URL is attached`() =
        test {
            val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.INVALID_RESPONSE, "origin failed"))
            whenever(discoveryWPAPIRestClient.discoverWPAPIBaseURL("https://test.com"))
                .thenReturn("https://test.com/wp-json/")
            whenever(discoveryWPAPIRestClient.verifyWPAPIV2Support("https://test.com/wp-json/"))
                .thenReturn("https://test.com/wp-json/")

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

            assertThat(result.error!!.wpApiDiscovery!!.wpApiBaseUrl).isEqualTo("https://test.com/wp-json/")
            verify(discoveryWPAPIRestClient).discoverWPAPIBaseURL("https://test.com")
            verify(discoveryWPAPIRestClient).verifyWPAPIV2Support("https://test.com/wp-json/")
        }

    @Test
    fun `given discovery advertises HTTP API root, when verifying fallback, then upgrade it to HTTPS`() = test {
        val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.INVALID_RESPONSE, "origin failed"))
        whenever(discoveryWPAPIRestClient.discoverWPAPIBaseURL("https://test.com"))
            .thenReturn("http://test.com/wp-json/")
        whenever(discoveryWPAPIRestClient.verifyWPAPIV2Support("https://test.com/wp-json/"))
            .thenReturn("https://test.com/wp-json/")

        val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

        assertThat(result.error?.wpApiDiscovery?.wpApiBaseUrl).isEqualTo("https://test.com/wp-json/")
        verify(discoveryWPAPIRestClient).verifyWPAPIV2Support("https://test.com/wp-json/")
    }

    @Test
    fun `given eligible site info error and missing link header, when fetching site info, then WP API base URL is null`() =
        test {
            val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.INVALID_RESPONSE, "origin failed"))
            whenever(discoveryWPAPIRestClient.discoverWPAPIBaseURL("https://test.com")).thenReturn(null)

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

            assertThat(result.error!!.wpApiDiscovery).isNotNull
            assertThat(result.error!!.wpApiDiscovery!!.wpApiBaseUrl).isNull()
            verify(discoveryWPAPIRestClient).discoverWPAPIBaseURL("https://test.com")
        }

    @Test
    fun `given eligible site info error and unsupported WP API, when fetching site info, then WP API base URL is null`() =
        test {
            val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.INVALID_RESPONSE, "origin failed"))
            whenever(discoveryWPAPIRestClient.discoverWPAPIBaseURL("https://test.com"))
                .thenReturn("https://test.com/wp-json/")
            whenever(discoveryWPAPIRestClient.verifyWPAPIV2Support("https://test.com/wp-json/")).thenReturn(null)

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

            assertThat(result.error!!.wpApiDiscovery).isNotNull
            assertThat(result.error!!.wpApiDiscovery!!.wpApiBaseUrl).isNull()
            verify(discoveryWPAPIRestClient).discoverWPAPIBaseURL("https://test.com")
            verify(discoveryWPAPIRestClient).verifyWPAPIV2Support("https://test.com/wp-json/")
        }

    @Test
    fun `given eligible site info error and discovery opt-out, when fetching site info, then discovery is not attempted`() =
        test {
            val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.INVALID_RESPONSE, "origin failed"))

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = false)

            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        }

    @Test
    fun `given non-date SSL site info error, when fetching site info, then return invalid site error`() = test {
        val urlUtilsMock = mockStatic(UrlUtils::class.java)
        try {
            whenever(UrlUtils.addUrlSchemeIfNeeded(any(), any())).thenAnswer { it.arguments[0] as String }
            val sslException = SSLHandshakeException("self signed certificate").apply {
                initCause(CertificateException("self signed"))
            }
            val error = WPComGsonNetworkError(
                BaseNetworkError(
                    GenericErrorType.INVALID_SSL_CERTIFICATE,
                    VolleyError(sslException)
                )
            )
            initGetResponse(ConnectSiteInfoResponse::class.java, null, error)

            val result = restClient.fetchConnectSiteInfoSync("test.com", discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.INVALID_SITE)
        } finally {
            urlUtilsMock.close()
        }
    }

    @Test
    fun `given expired SSL certificate site info error, when fetching site info, then return certificate validity error`() =
        test {
            val sslException = SSLHandshakeException("certificate expired").apply {
                initCause(CertificateExpiredException("expired"))
            }

            val result = fetchConnectSiteInfoWithInvalidSslError(sslException, discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.TLS_CERTIFICATE_VALIDITY_ERROR)
            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        }

    @Test
    fun `given not yet valid SSL certificate site info error, when fetching site info, then return certificate validity error`() =
        test {
            val sslException = SSLHandshakeException("certificate not yet valid").apply {
                initCause(CertificateNotYetValidException("not yet valid"))
            }

            val result = fetchConnectSiteInfoWithInvalidSslError(sslException, discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.TLS_CERTIFICATE_VALIDITY_ERROR)
            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        }

    @Test
    fun `given message-only SSL certificate validity site info error, when fetching site info, then return certificate validity error`() =
        test {
            val result = fetchConnectSiteInfoWithInvalidSslError(
                SSLHandshakeException("certificate has expired"),
                discoverWPAPIOnFailure = true
            )

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.TLS_CERTIFICATE_VALIDITY_ERROR)
            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        }

    @Test
    fun `given network error with SSL certificate validity cause, when fetching site info, then return certificate validity error`() =
        test {
            val sslException = SSLHandshakeException("certificate expired").apply {
                initCause(CertificateExpiredException("expired"))
            }
            val error = WPComGsonNetworkError(
                BaseNetworkError(
                    GenericErrorType.NETWORK_ERROR,
                    VolleyError(sslException)
                )
            )

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.TLS_CERTIFICATE_VALIDITY_ERROR)
            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        }

    @Test
    fun `given Android no connection certificate validity error, when fetching site info, then return certificate validity error`() =
        test {
            val certificateException = CertificateException("Unacceptable certificate: CN=E8").apply {
                stackTrace = arrayOf(
                    StackTraceElement(
                        "com.android.org.conscrypt.OpenSSLX509Certificate",
                        "checkValidity",
                        "OpenSSLX509Certificate.java",
                        266
                    )
                )
            }
            val sslException = SSLHandshakeException("Unacceptable certificate").apply {
                initCause(certificateException)
            }
            val volleyError = NoConnectionError(sslException)
            val error = WPComGsonNetworkError(
                BaseNetworkError(
                    GenericErrorType.NO_CONNECTION,
                    volleyError
                )
            )

            val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

            assertThat(result.error).isNotNull
            assertThat(result.error!!.type).isEqualTo(SiteErrorType.TLS_CERTIFICATE_VALIDITY_ERROR)
            assertThat(result.error!!.wpApiDiscovery).isNull()
            verifyNoInteractions(discoveryWPAPIRestClient)
        }

    @Test
    fun `given opted-in no connection site info error, when fetching site info, then discovery state is attached`() =
        test {
            assertOptedInConnectivityErrorDiscoversWPAPI(GenericErrorType.NO_CONNECTION)
        }

    @Test
    fun `given opted-in network site info error, when fetching site info, then discovery state is attached`() =
        test {
            assertOptedInConnectivityErrorDiscoversWPAPI(GenericErrorType.NETWORK_ERROR)
        }

    @Test
    fun `given opted-in timeout site info error, when fetching site info, then discovery state is attached`() =
        test {
            assertOptedInConnectivityErrorDiscoversWPAPI(GenericErrorType.TIMEOUT)
        }

    @Test
    fun `given default no connection site info error, when fetching site info, then discovery is not attempted`() =
        test {
            assertDefaultConnectivityErrorSkipsWPAPIDiscovery(GenericErrorType.NO_CONNECTION)
        }

    @Test
    fun `given default network site info error, when fetching site info, then discovery is not attempted`() =
        test {
            assertDefaultConnectivityErrorSkipsWPAPIDiscovery(GenericErrorType.NETWORK_ERROR)
        }

    @Test
    fun `given default timeout site info error, when fetching site info, then discovery is not attempted`() =
        test {
            assertDefaultConnectivityErrorSkipsWPAPIDiscovery(GenericErrorType.TIMEOUT)
        }

    @Test
    fun `given a Jetpack site, when fetching site info, then fetch app passwords url from root endpoint`() = test {
        initSiteResponse(
            SiteWPComRestResponse().apply {
                ID = siteId
                URL = "site.com"
                jetpack = true
                jetpack_connection = true
            }
        )
        val response = RootWPAPIRestResponse(
            authentication = RootWPAPIRestResponse.Authentication(
                applicationPasswords = RootWPAPIRestResponse.Authentication.ApplicationPasswords(
                    endpoints = RootWPAPIRestResponse.Authentication.ApplicationPasswords.Endpoints(
                        authorization = "https://test.com/application-passwords"
                    )
                )
            )
        )

        initRootEndpointResponse(response)

        val result = restClient.fetchSite(site)

        assertThat(result.applicationPasswordsAuthorizeUrl).isEqualTo(
            response.authentication?.applicationPasswords?.endpoints?.authorization
        )
    }

    @Test
    fun `given a Jetpack CP site, when fetching site info, then use root endpoint`() = test {
        val jetpackCPSite = SiteModel().apply {
            setIsJetpackConnected(false)
            setIsJetpackCPConnected(false)
        }
        val response = RootWPAPIRestResponse(
            name = "Test site",
            description = "Description",
            authentication = RootWPAPIRestResponse.Authentication(
                applicationPasswords = RootWPAPIRestResponse.Authentication.ApplicationPasswords(
                    endpoints = RootWPAPIRestResponse.Authentication.ApplicationPasswords.Endpoints(
                        authorization = "https://test.com/application-passwords"
                    )
                )
            )
        )

        initRootEndpointResponse(response)

        val result = restClient.fetchSite(jetpackCPSite)

        assertThat(result.name).isEqualTo(response.name)
        assertThat(result.applicationPasswordsAuthorizeUrl).isEqualTo(
            response.authentication?.applicationPasswords?.endpoints?.authorization
        )
    }

    @Test
    fun `given root endpoint advertises HTTP on another URL, when fetching site, then keep the WPCom URL and require configuration`() = test {
        val jetpackCPSite = SiteModel().apply {
            url = "https://test.com"
            setIsJetpackConnected(false)
        }
        initRootEndpointResponse(
            RootWPAPIRestResponse(
                url = "http://test.com/wp",
                namespaces = listOf("wc/v3"),
                authentication = RootWPAPIRestResponse.Authentication(
                    applicationPasswords = RootWPAPIRestResponse.Authentication.ApplicationPasswords(
                        endpoints = RootWPAPIRestResponse.Authentication.ApplicationPasswords.Endpoints(
                            authorization = "http://test.com/application-passwords"
                        )
                    )
                ),
            )
        )

        val result = restClient.fetchSite(jetpackCPSite)

        assertThat(result.url).isEqualTo("https://test.com")
        assertThat(result.applicationPasswordsAuthorizeUrl).isEqualTo("https://test.com/application-passwords")
        assertThat(result.httpsConfigurationState)
            .isEqualTo(SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS)
    }

    @Test
    fun `given root endpoint server URL is invalid, when fetching site, then fail without changing stored state`() = test {
        val jetpackCPSite = SiteModel().apply {
            url = "https://test.com"
            name = "Original"
            httpsConfigurationState = SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS
            setIsJetpackConnected(false)
        }
        initRootEndpointResponse(RootWPAPIRestResponse(name = "Updated", url = "ftp://test.com"))

        val result = restClient.fetchSite(jetpackCPSite)

        assertThat(result.isError).isTrue()
        assertThat(result.error.type).isEqualTo(GenericErrorType.INVALID_RESPONSE)
        assertThat(jetpackCPSite.name).isEqualTo("Original")
        assertThat(jetpackCPSite.httpsConfigurationState)
            .isEqualTo(SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS)
    }

    @Test
    fun `given Jetpack CP sites, when fetching sites, then use root endpoint for additional data`() = test {
        val wpComSiteResponse = SiteWPComRestResponse()
        wpComSiteResponse.ID = siteId
        val name = "Test site"
        wpComSiteResponse.name = name
        wpComSiteResponse.URL = "site.com"
        wpComSiteResponse.jetpack = false
        wpComSiteResponse.jetpack_connection = true

        val sitesResponse = SitesResponse()
        sitesResponse.sites = listOf(wpComSiteResponse)
        initSitesResponse(sitesResponse)

        val rootResponse = RootWPAPIRestResponse(
            name = "Updated name",
            description = "Description",
            authentication = RootWPAPIRestResponse.Authentication(
                applicationPasswords = RootWPAPIRestResponse.Authentication.ApplicationPasswords(
                    endpoints = RootWPAPIRestResponse.Authentication.ApplicationPasswords.Endpoints(
                        authorization = "https://test.com/application-passwords"
                    )
                )
            )
        )
        initRootEndpointResponse(rootResponse)

        val result = restClient.fetchSites(emptyList(), false)

        assertThat(result.sites).hasSize(1)
        val site = result.sites[0]
        assertThat(site.name).isEqualTo(rootResponse.name)
        assertThat(site.applicationPasswordsAuthorizeUrl).isEqualTo(
            rootResponse.authentication?.applicationPasswords?.endpoints?.authorization
        )
    }

    private suspend fun initSiteResponse(
        data: SiteWPComRestResponse? = null,
        error: WPComGsonNetworkError? = null
    ): Response<SiteWPComRestResponse> {
        return initGetResponse(SiteWPComRestResponse::class.java, data ?: mock(), error)
    }

    private suspend fun initSitesResponse(
        data: SitesResponse? = null,
        error: WPComGsonNetworkError? = null
    ): Response<SitesResponse> {
        return initGetResponse(SitesResponse::class.java, data ?: mock(), error)
    }

    private suspend fun initSitesFeaturesResponse(
        data: SitesFeaturesRestResponse? = null,
        error: WPComGsonNetworkError? = null
    ): Response<SitesFeaturesRestResponse> {
        return initGetResponse(
            clazz = SitesFeaturesRestResponse::class.java,
            data = data ?: SitesFeaturesRestResponse(emptyMap()),
            error = error
        )
    }

    private suspend fun initRootEndpointResponse(
        data: RootWPAPIRestResponse = RootWPAPIRestResponse(),
        error: WPComGsonNetworkError? = null
    ): JetpackResponse<RootWPAPIRestResponse> {
        val response = if (error != null) {
            JetpackResponse.JetpackError(error)
        } else {
            JetpackResponse.JetpackSuccess(data, emptyList())
        }

        whenever(
            jetpackTunnelGsonRequestBuilder.syncGetRequest(
                restClient = eq(restClient),
                site = any(),
                url = eq("/"),
                params = any(),
                clazz = eq(RootWPAPIRestResponse::class.java),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                retryPolicy = anyOrNull()
            )
        ).thenReturn(response)

        return response
    }

    private suspend fun <T> initGetResponse(
        clazz: Class<T>,
        data: T?,
        error: WPComGsonNetworkError? = null
    ): Response<T> {
        if (error == null && data == null) {
            error("Either data or error must be provided")
        }
        val response = if (error != null) Response.Error(error) else Success<T>(data!!, emptyList())
        whenever(
            wpComGsonRequestBuilder.syncGetRequest(
                eq(restClient),
                urlCaptor.capture(),
                paramsCaptor.capture(),
                eq(clazz),
                any(),
                any(),
                any(),
                customGsonBuilder = anyOrNull(),
                authenticatedRequest = any()
            )
        ).thenReturn(response)
        return response
    }

    private suspend fun fetchConnectSiteInfoWithInvalidSslError(
        sslException: SSLHandshakeException,
        discoverWPAPIOnFailure: Boolean = false
    ): ConnectSiteInfoPayload {
        val error = WPComGsonNetworkError(
            BaseNetworkError(
                GenericErrorType.INVALID_SSL_CERTIFICATE,
                VolleyError(sslException)
            )
        )
        return fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure)
    }

    private suspend fun fetchConnectSiteInfoWithError(
        error: WPComGsonNetworkError,
        discoverWPAPIOnFailure: Boolean = false
    ): ConnectSiteInfoPayload {
        val urlUtilsMock = mockStatic(UrlUtils::class.java)
        try {
            whenever(UrlUtils.addUrlSchemeIfNeeded(any(), any())).thenAnswer { it.arguments[0] as String }
            initGetResponse(ConnectSiteInfoResponse::class.java, null, error)

            return restClient.fetchConnectSiteInfoSync("test.com", discoverWPAPIOnFailure)
        } finally {
            urlUtilsMock.close()
        }
    }

    private suspend fun assertOptedInConnectivityErrorDiscoversWPAPI(type: GenericErrorType) {
        val error = WPComGsonNetworkError(BaseNetworkError(type, VolleyError("Android connectivity failure")))
        whenever(discoveryWPAPIRestClient.discoverWPAPIBaseURL("https://test.com"))
            .thenReturn("https://test.com/wp-json/")
        whenever(discoveryWPAPIRestClient.verifyWPAPIV2Support("https://test.com/wp-json/"))
            .thenReturn("https://test.com/wp-json/")

        val result = fetchConnectSiteInfoWithError(error, discoverWPAPIOnFailure = true)

        assertThat(result.error).isNotNull
        assertThat(result.error!!.type).isEqualTo(SiteErrorType.WORDPRESS_COM_CONNECTIVITY_ERROR)
        assertThat(result.error!!.wpApiDiscovery).isNotNull
        assertThat(result.error!!.wpApiDiscovery!!.connectSiteInfoApiError).isEqualTo(error.apiError)
        assertThat(result.error!!.wpApiDiscovery!!.wpApiBaseUrl).isEqualTo("https://test.com/wp-json/")
        verify(discoveryWPAPIRestClient).discoverWPAPIBaseURL("https://test.com")
        verify(discoveryWPAPIRestClient).verifyWPAPIV2Support("https://test.com/wp-json/")
    }

    private suspend fun assertDefaultConnectivityErrorSkipsWPAPIDiscovery(type: GenericErrorType) {
        val error = WPComGsonNetworkError(BaseNetworkError(type, VolleyError("Android connectivity failure")))

        val result = fetchConnectSiteInfoWithError(error)

        assertThat(result.error).isNotNull
        assertThat(result.error!!.type).isEqualTo(SiteErrorType.WORDPRESS_COM_CONNECTIVITY_ERROR)
        assertThat(result.error!!.wpApiDiscovery).isNull()
        verifyNoInteractions(discoveryWPAPIRestClient)
    }

    private fun assertParseErrorReported(url: String) {
        val eventCaptor = argumentCaptor<OnUnexpectedError>()
        verify(dispatcher).emitChange(eventCaptor.capture())

        assertThat(eventCaptor.firstValue.description).isEqualTo("API response parse error")
        assertThat(eventCaptor.firstValue.extras[OnUnexpectedError.KEY_URL]).isEqualTo(url)
    }
}
