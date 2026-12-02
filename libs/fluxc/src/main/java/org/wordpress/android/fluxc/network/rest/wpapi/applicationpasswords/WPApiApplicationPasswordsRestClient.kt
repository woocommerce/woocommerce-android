package org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords

import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.RetryPolicy
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Credentials
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.generated.endpoint.WPAPI
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.UserAgent
import org.wordpress.android.fluxc.network.rest.wpapi.BaseWPAPIRestClient
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticator
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPIGsonRequest
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPIGsonRequestBuilder
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPIResponse
import org.wordpress.android.fluxc.network.rest.wpapi.wpApiSuccessListener
import org.wordpress.android.fluxc.utils.HttpsUrlNormalizer
import org.wordpress.android.fluxc.utils.extensions.slashJoin
import org.wordpress.android.util.AppLog
import org.wordpress.android.util.AppLog.T
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlin.coroutines.resume

private const val UNAUTHORIZED = 401
private const val VALIDITY_CHECK_TIMEOUT_MS = 10_000
private val INVALID_CREDENTIAL_ERROR_CODES = setOf("incorrect_password", "invalid_username", "invalid_email")

@Singleton
internal class WPApiApplicationPasswordsRestClient @Inject constructor(
    private val wpApiGsonRequestBuilder: WPAPIGsonRequestBuilder,
    private val cookieNonceAuthenticator: CookieNonceAuthenticator,
    private val httpsUrlNormalizer: HttpsUrlNormalizer,
    @Named("no-cookies") private val noCookieRequestQueue: RequestQueue,
    @Named("regular") requestQueue: RequestQueue,
    dispatcher: Dispatcher,
    private val userAgent: UserAgent
) : BaseWPAPIRestClient(dispatcher, requestQueue, userAgent) {
    suspend fun createApplicationPassword(
        site: SiteModel,
        applicationName: String
    ): ApplicationPasswordCreationPayload {
        AppLog.d(T.MAIN, "Create an application password using Cookie Authentication")
        val path = WPAPI.users.me.application_passwords.urlV2

        val response = cookieNonceAuthenticator.makeAuthenticatedWPAPIRequest(site) { nonce ->
            wpApiGsonRequestBuilder.syncPostRequest(
                restClient = this,
                url = site.buildUrl(path),
                body = mapOf("name" to applicationName),
                clazz = ApplicationPasswordCreationResponse::class.java,
                nonce = nonce.value,
                readableBodyCheck = { it.password != null }
            )
        }

        return when (response) {
            is WPAPIResponse.Success<ApplicationPasswordCreationResponse> -> {
                response.data?.password?.let {
                    ApplicationPasswordCreationPayload(it, response.data.uuid)
                } ?: ApplicationPasswordCreationPayload(
                    BaseNetworkError(
                        GenericErrorType.UNKNOWN,
                        "Password missing from response"
                    )
                )
            }

            is WPAPIResponse.Error<ApplicationPasswordCreationResponse> ->
                ApplicationPasswordCreationPayload(response.error)
        }
    }

    suspend fun fetchApplicationPasswordUUID(
        site: SiteModel,
        applicationName: String
    ): ApplicationPasswordUUIDFetchPayload {
        AppLog.d(T.MAIN, "Fetch application password UUID using Cookie authentication")
        val path = WPAPI.users.me.application_passwords.urlV2
        val response = cookieNonceAuthenticator.makeAuthenticatedWPAPIRequest(site) { nonce ->
            wpApiGsonRequestBuilder.syncGetRequest(
                restClient = this,
                url = site.buildUrl(path),
                clazz = Array<ApplicationPasswordsFetchResponse>::class.java,
                nonce = nonce.value
            )
        }

        return when (response) {
            is WPAPIResponse.Success -> {
                val listedPassword = response.data?.firstOrNull { it.name == applicationName }
                listedPassword?.uuid?.let {
                    ApplicationPasswordUUIDFetchPayload(it)
                } ?: ApplicationPasswordUUIDFetchPayload(
                    BaseNetworkError(
                        GenericErrorType.UNKNOWN,
                        if (listedPassword == null) {
                            "UUID for application password $applicationName was not found"
                        } else {
                            "UUID missing from response"
                        }
                    )
                )
            }

            is WPAPIResponse.Error -> ApplicationPasswordUUIDFetchPayload(response.error)
        }
    }

    suspend fun deleteApplicationPassword(
        site: SiteModel,
        uuid: ApplicationPasswordUUID
    ): ApplicationPasswordDeletionPayload {
        AppLog.d(T.MAIN, "Delete application password")
        val path = WPAPI.users.me.application_passwords.uuid(uuid).urlV2

        val response = cookieNonceAuthenticator.makeAuthenticatedWPAPIRequest(site) { nonce ->
            wpApiGsonRequestBuilder.syncDeleteRequest(
                restClient = this,
                url = site.buildUrl(path),
                clazz = ApplicationPasswordDeleteResponse::class.java,
                nonce = nonce.value
            )
        }

        return response.toPayload()
    }

    /**
     * Asks the site whether [credentials] are still accepted. The introspection endpoint is used because a
     * 401 from it can only mean the credentials themselves were rejected: WordPress answers every permission
     * failure here with `rest_authorization_required_code()`, which is 403 when a user is authenticated and
     * 401 when none is. A 401 with a WordPress core credential code, or without any code, means the credentials
     * were refused ([ApplicationPasswordValidity.Invalid]). A 401 with a plugin code is kept apart as
     * [ApplicationPasswordValidity.Rejected], and any other status, including 403, is
     * [ApplicationPasswordValidity.Unknown] rather than a rejection.
     */
    suspend fun checkApplicationPasswordValidity(
        site: SiteModel,
        credentials: ApplicationPasswordCredentials
    ): ApplicationPasswordValidity {
        AppLog.d(T.MAIN, "Check the application password validity using the /introspect endpoint")

        val response = invokeRequestUsingBasicAuth<ApplicationPasswordsFetchResponse>(
            site = site,
            credentials = credentials,
            path = WPAPI.users.me.application_passwords.introspect.urlV2,
            method = Request.Method.GET,
            // Callers wait on this check, so answer or give up quickly rather than retrying for a minute.
            retryPolicy = DefaultRetryPolicy(VALIDITY_CHECK_TIMEOUT_MS, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT)
        )

        return when (response) {
            is WPAPIResponse.Success -> ApplicationPasswordValidity.Valid
            is WPAPIResponse.Error -> {
                val statusCode = response.error.volleyError?.networkResponse?.statusCode
                if (statusCode != UNAUTHORIZED) {
                    ApplicationPasswordValidity.Unknown
                } else {
                    val errorCode = response.error.errorCode
                    when {
                        errorCode == ApplicationPasswordsManager.APPLICATION_PASSWORDS_DISABLED_USER_ERROR_CODE ->
                            ApplicationPasswordValidity.FeatureUnavailable(response.error)

                        errorCode.isNullOrBlank() || errorCode in INVALID_CREDENTIAL_ERROR_CODES ->
                            ApplicationPasswordValidity.Invalid

                        else -> ApplicationPasswordValidity.Rejected
                    }
                }
            }
        }
    }

    suspend fun deleteApplicationPassword(
        site: SiteModel,
        credentials: ApplicationPasswordCredentials
    ): ApplicationPasswordDeletionPayload {
        AppLog.d(T.MAIN, "Delete application password using Basic Authentication")

        val uuid = credentials.uuid ?: fetchApplicationPasswordUsingBasicAuth(site, credentials).let {
            if (it.isError) return ApplicationPasswordDeletionPayload(it.error)
            it.uuid
        }

        return deleteApplicationPasswordUsingBasicAuth(site, credentials, uuid).toPayload()
    }

    private suspend fun fetchApplicationPasswordUsingBasicAuth(
        site: SiteModel,
        applicationPasswordCredentials: ApplicationPasswordCredentials
    ): ApplicationPasswordUUIDFetchPayload {
        AppLog.d(T.MAIN, "Fetching application password UUID using the /introspect endpoint")

        val path = WPAPI.users.me.application_passwords.introspect.urlV2

        val response = invokeRequestUsingBasicAuth<ApplicationPasswordsFetchResponse>(
            site = site,
            path = path,
            credentials = applicationPasswordCredentials,
            method = Request.Method.GET,
        )

        return when (response) {
            is WPAPIResponse.Success -> response.data?.uuid?.let {
                ApplicationPasswordUUIDFetchPayload(it)
            } ?: ApplicationPasswordUUIDFetchPayload(
                BaseNetworkError(
                    GenericErrorType.UNKNOWN,
                    if (response.data == null) "Response is empty" else "UUID missing from response"
                )
            )

            is WPAPIResponse.Error -> ApplicationPasswordUUIDFetchPayload(response.error)
        }
    }

    private suspend fun deleteApplicationPasswordUsingBasicAuth(
        site: SiteModel,
        credentials: ApplicationPasswordCredentials,
        uuid: ApplicationPasswordUUID
    ): WPAPIResponse<ApplicationPasswordDeleteResponse> {
        val path = WPAPI.users.me.application_passwords.uuid(uuid).urlV2

        return invokeRequestUsingBasicAuth(
            site = site,
            credentials = credentials,
            path = path,
            method = Request.Method.DELETE
        )
    }

    private fun WPAPIResponse<ApplicationPasswordDeleteResponse>.toPayload() = when (this) {
        is WPAPIResponse.Success<ApplicationPasswordDeleteResponse> -> {
            data?.let {
                ApplicationPasswordDeletionPayload(it.deleted)
            } ?: ApplicationPasswordDeletionPayload(
                BaseNetworkError(
                    GenericErrorType.UNKNOWN,
                    "Response is empty"
                )
            )
        }

        is WPAPIResponse.Error<ApplicationPasswordDeleteResponse> -> {
            ApplicationPasswordDeletionPayload(error)
        }
    }

    private suspend inline fun <reified T> invokeRequestUsingBasicAuth(
        site: SiteModel,
        credentials: ApplicationPasswordCredentials,
        path: String,
        method: Int,
        retryPolicy: RetryPolicy? = null
    ): WPAPIResponse<T> {
        return suspendCancellableCoroutine { continuation ->
            val request = WPAPIGsonRequest(
                method,
                site.buildUrl(path),
                emptyMap(),
                emptyMap(),
                T::class.java,
                /* listener = */
                wpApiSuccessListener { continuation.resume(it) },
                /* errorListener = */
                { continuation.resume(WPAPIResponse.Error(it)) }
            )

            request.addHeader("Authorization", Credentials.basic(credentials.userName, credentials.password))
            request.setUserAgent(userAgent.apiUserAgent)
            retryPolicy?.let { request.retryPolicy = it }

            noCookieRequestQueue.add(request)

            continuation.invokeOnCancellation {
                request.cancel()
            }
        }
    }

    private fun SiteModel.buildUrl(path: String): String {
        val baseUrl = wpApiRestUrl ?: url.slashJoin("/wp-json")
        return httpsUrlNormalizer.normalize(baseUrl.slashJoin(path)).normalizedUrl
    }
}
