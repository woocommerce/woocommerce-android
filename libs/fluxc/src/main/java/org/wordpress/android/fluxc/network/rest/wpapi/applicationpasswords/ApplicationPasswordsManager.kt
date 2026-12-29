package org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords

import com.android.volley.NetworkResponse
import com.android.volley.VolleyError
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError
import org.wordpress.android.fluxc.network.rest.wpapi.toWPAPINetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComGsonNetworkError
import org.wordpress.android.fluxc.utils.AppLogWrapper
import org.wordpress.android.fluxc.utils.CurrentTimeProvider
import org.wordpress.android.util.AppLog
import org.wordpress.android.util.AppLog.T.MAIN
import java.security.GeneralSecurityException
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton

private const val UNAUTHORIZED = 401
private const val CONFLICT = 409
private const val NOT_FOUND = 404
private const val LOGIN_REQUEST_PATH = "login"

@Singleton
internal class ApplicationPasswordsManager @Inject constructor(
    private val applicationPasswordsStore: ApplicationPasswordsStore,
    private val jetpackApplicationPasswordsRestClient: JetpackApplicationPasswordsRestClient,
    private val wpApiApplicationPasswordsRestClient: WPApiApplicationPasswordsRestClient,
    private val configuration: ApplicationPasswordsConfiguration,
    private val currentTimeProvider: CurrentTimeProvider,
    private val appLogWrapper: AppLogWrapper,
    private val listener: Optional<ApplicationPasswordsListener>
) {
    private val mutexLock = Mutex()
    private val validationMutex = Mutex()
    private var lastValidation: CachedValidation? = null
    private val failedCreations: MutableMap<Int, FailedCreation> = mutableMapOf()

    private val applicationName
        get() = configuration.applicationName

    /**
     * Checks whether the site supports creating new Application Passwords using the API, and the different cases are:
     * 1. For Jetpack sites, we always can call the API using the WordPress.com token.
     * 2. For self-hosted sites, we need to check if we have persisted credentials, otherwise we can't create it. This
     *    case happens when a site's Application Password was saved directly to the [ApplicationPasswordsStore],
     *    which happens during the Web Authorization.
     */
    private val SiteModel.supportsApplicationPasswordsGeneration
        get() = origin == SiteModel.ORIGIN_WPCOM_REST ||
            (!username.isNullOrEmpty() && !password.isNullOrEmpty())

    suspend fun getApplicationCredentials(
        site: SiteModel,
        requestPath: String,
        scenario: ApplicationPasswordGenerationScenario = ApplicationPasswordGenerationScenario.GENERATION
    ): ApplicationPasswordCreationResult = mutexLock.withLock {
        try {
            getOrCreateCredentials(site, requestPath, scenario)
        } catch (e: GeneralSecurityException) {
            ApplicationPasswordCreationResult.Failure(e.toKeystoreError())
        }
    }

    private suspend fun getOrCreateCredentials(
        site: SiteModel,
        requestPath: String,
        scenario: ApplicationPasswordGenerationScenario
    ): ApplicationPasswordCreationResult {
        if (site.isWPCom) {
            val error = WPAPINetworkError(
                BaseNetworkError(
                    GenericErrorType.UNKNOWN,
                    "Simple WPCom sites don't support application passwords"
                )
            )
            notifyFeatureUnavailable(site, error, requestPath, scenario)
            return ApplicationPasswordCreationResult.NotSupported(error)
        }
        val existingPassword = applicationPasswordsStore.getCredentials(site)
        if (existingPassword != null) {
            return ApplicationPasswordCreationResult.Existing(existingPassword)
        }

        val previousFailure = failedCreations[site.id]
        val now = nowMillis()
        previousFailure
            ?.takeIf { now - it.failedAt in 0 until it.cooldownMs }
            ?.let {
                appLogWrapper.d(
                    MAIN,
                    "Skipping application password creation, the last attempt failed ${now - it.failedAt} ms ago"
                )
                return ApplicationPasswordCreationResult.Failure(it.error)
            }

        val usernamePayload = getOrFetchUsername(site)
        return when {
            usernamePayload.isError -> ApplicationPasswordCreationResult.Failure(usernamePayload.error)
            else -> createApplicationPassword(site, usernamePayload.userName)
        }.also { result ->
            when (result) {
                is ApplicationPasswordCreationResult.Created -> {
                    applicationPasswordsStore.saveCredentials(site, result.credentials)
                    failedCreations.remove(site.id)
                    notifyPasswordCreated(scenario)
                }

                is ApplicationPasswordCreationResult.Failure -> {
                    recordFailure(site, result.error, previousFailure)
                    notifyPasswordGenerationFailed(result.error, requestPath, scenario)
                }

                is ApplicationPasswordCreationResult.NotSupported -> {
                    recordFailure(site, result.originalError, previousFailure)
                    notifyFeatureUnavailable(site, result.originalError, requestPath, scenario)
                }

                is ApplicationPasswordCreationResult.Existing -> Unit
            }
        }
    }

    suspend fun ensureApplicationPassword(site: SiteModel): ApplicationPasswordCreationResult {
        clearCreationCooldown(site)
        return getApplicationCredentials(site, LOGIN_REQUEST_PATH)
    }

    private suspend fun clearCreationCooldown(site: SiteModel) {
        mutexLock.withLock {
            failedCreations.remove(site.id)
        }
    }

    private fun recordFailure(site: SiteModel, error: BaseNetworkError, previousFailure: FailedCreation?) {
        val cooldownMs = if (previousFailure == null || error.type.isConnectionFailure()) {
            INITIAL_COOLDOWN_MS
        } else {
            minOf(previousFailure.cooldownMs * 2, MAX_COOLDOWN_MS)
        }
        failedCreations[site.id] = FailedCreation(error, nowMillis(), cooldownMs)
    }

    private fun notifyPasswordCreated(scenario: ApplicationPasswordGenerationScenario) {
        if (listener.isPresent) listener.get().onNewPasswordCreated(scenario)
    }

    private fun notifyPasswordGenerationFailed(
        error: BaseNetworkError,
        path: String,
        scenario: ApplicationPasswordGenerationScenario
    ) {
        if (listener.isPresent) {
            listener.get().onPasswordGenerationFailed(error.toWPAPINetworkError(), path, scenario)
        }
    }

    private fun notifyFeatureUnavailable(
        site: SiteModel,
        error: BaseNetworkError,
        path: String,
        scenario: ApplicationPasswordGenerationScenario
    ) {
        if (listener.isPresent) {
            listener.get().onFeatureUnavailable(site, error.toWPAPINetworkError(), path, scenario)
        }
    }

    private fun GenericErrorType.isConnectionFailure() = this == GenericErrorType.NO_CONNECTION ||
        this == GenericErrorType.NETWORK_ERROR || this == GenericErrorType.TIMEOUT

    /**
     * Decides what a 401 received from an API endpoint means for the saved application password. A 401 is not
     * proof of that on its own: plugins reuse the status code for their own authorization failures, so the
     * credentials are verified against the site before being deleted.
     *
     * When the check can't be completed we fall back to [supportsApplicationPasswordsGeneration], so that a
     * credential we wouldn't be able to replace is never destroyed on an inconclusive signal.
     */
    suspend fun evaluateUnauthorizedResponse(
        site: SiteModel,
        credentials: ApplicationPasswordCredentials,
        requestPath: String
    ): ApplicationPasswordValidity {
        val outcome = checkValidity(site, credentials)
        return when (val validity = outcome.validity) {
            ApplicationPasswordValidity.Valid -> {
                appLogWrapper.d(MAIN, "The application password is still valid, the 401 came from the endpoint")
                validity
            }

            ApplicationPasswordValidity.Invalid -> {
                appLogWrapper.w(MAIN, "The application password was rejected by the site, it needs to be replaced")
                validity
            }

            is ApplicationPasswordValidity.FeatureUnavailable -> {
                appLogWrapper.w(MAIN, "Application passwords are disabled for this user on the site")
                // A burst of 401s shares one cached verdict, so only the probe that produced it reports it.
                if (!outcome.fromCache) {
                    notifyFeatureUnavailable(
                        site,
                        validity.error,
                        requestPath,
                        ApplicationPasswordGenerationScenario.REGENERATION
                    )
                }
                validity
            }

            ApplicationPasswordValidity.Rejected -> {
                appLogWrapper.w(MAIN, "The site rejected the application password with a plugin error, keeping it")
                validity
            }

            ApplicationPasswordValidity.Unknown -> {
                appLogWrapper.w(MAIN, "Couldn't verify the application password")
                if (site.supportsApplicationPasswordsGeneration) {
                    ApplicationPasswordValidity.Invalid
                } else {
                    ApplicationPasswordValidity.Unknown
                }
            }
        }
    }

    /**
     * A screen usually fans out several requests at once, so a single failing endpoint answers each of them
     * with its own 401. Serialize the check and reuse a fresh result so the site is asked once per burst
     * instead of once per response. The key includes the credentials, so a replaced password is never
     * matched against the previous verdict.
     *
     * The age is checked as a range because [currentTimeProvider] follows the wall clock: a backwards step
     * would otherwise leave the entry permanently "fresh".
     */
    private suspend fun checkValidity(
        site: SiteModel,
        credentials: ApplicationPasswordCredentials
    ): ValidationOutcome = validationMutex.withLock {
        val now = nowMillis()
        lastValidation
            ?.takeIf { it.matches(site, credentials) && now - it.checkedAt in 0 until VALIDATION_RESULT_TTL_MS }
            ?.let {
                appLogWrapper.d(MAIN, "Reusing the application password validity checked moments ago")
                return@withLock ValidationOutcome(it.validity, fromCache = true)
            }

        val validity = wpApiApplicationPasswordsRestClient.checkApplicationPasswordValidity(site, credentials)
        lastValidation = CachedValidation(site.id, credentials, validity, checkedAt = nowMillis())
        ValidationOutcome(validity, fromCache = false)
    }

    private fun nowMillis() = currentTimeProvider.currentDate().time

    /**
     * Drops the memoized verdict once a password is revoked on purpose, so neither it nor the credentials it
     * holds outlive the password itself.
     */
    private suspend fun forgetCachedValidity() = validationMutex.withLock {
        lastValidation = null
    }

    private suspend fun getOrFetchUsername(site: SiteModel): UsernameFetchPayload {
        return if (site.origin == SiteModel.ORIGIN_WPCOM_REST) {
            jetpackApplicationPasswordsRestClient.fetchWPAdminUsername(site)
        } else {
            site.username?.let { UsernameFetchPayload(it) }
                ?: UsernameFetchPayload(
                    BaseNetworkError(
                        GenericErrorType.UNKNOWN,
                        "Username is missing for the site"
                    )
                )
        }
    }

    private suspend fun createApplicationPassword(
        site: SiteModel,
        username: String
    ): ApplicationPasswordCreationResult {
        if (!site.supportsApplicationPasswordsGeneration) {
            return ApplicationPasswordCreationResult.Failure(
                WPAPINetworkError(
                    BaseNetworkError(
                        GenericErrorType.NOT_AUTHENTICATED,
                        "Site password is missing. " +
                            "The application password was probably authorized using the Web flow",
                        VolleyError(
                            NetworkResponse(
                                UNAUTHORIZED, null, true, System.currentTimeMillis(), emptyList()
                            )
                        )
                    )
                )
            )
        }

        val payload = if (site.origin == SiteModel.ORIGIN_WPCOM_REST) {
            jetpackApplicationPasswordsRestClient.createApplicationPassword(
                site = site,
                applicationName = applicationName
            )
        } else {
            wpApiApplicationPasswordsRestClient.createApplicationPassword(
                site = site,
                applicationName = applicationName
            )
        }

        return handleApplicationPasswordCreationResult(site, username, payload)
    }

    private suspend fun handleApplicationPasswordCreationResult(
        site: SiteModel,
        username: String,
        payload: ApplicationPasswordCreationPayload,
    ): ApplicationPasswordCreationResult {
        return when {
            !payload.isError -> ApplicationPasswordCreationResult.Created(
                ApplicationPasswordCredentials(
                    userName = username,
                    password = payload.password,
                    uuid = payload.uuid
                )
            )

            else -> {
                val statusCode = payload.error.volleyError?.networkResponse?.statusCode
                val errorCode = payload.error.let {
                    when (it) {
                        is WPComGsonNetworkError -> it.apiError
                        is WPAPINetworkError -> it.errorCode
                        else -> null
                    }
                }
                when {
                    statusCode == CONFLICT -> {
                        appLogWrapper.w(AppLog.T.MAIN, "Application Password already exists")
                        when (val deletionResult = deleteConflictedApplicationPassword(site)) {
                            ApplicationPasswordDeletionResult.Success ->
                                createApplicationPassword(site, username)

                            is ApplicationPasswordDeletionResult.Failure ->
                                ApplicationPasswordCreationResult.Failure(deletionResult.error)
                        }
                    }

                    payload.error.meansApplicationPasswordsNotSupported(statusCode, errorCode) -> {
                        appLogWrapper.w(
                            MAIN,
                            "Application Password feature not supported, " +
                                "status code: $statusCode, errorCode: $errorCode"
                        )
                        ApplicationPasswordCreationResult.NotSupported(payload.error)
                    }

                    else -> {
                        appLogWrapper.w(
                            AppLog.T.MAIN,
                            "Application Password creation failed ${payload.error.type}"
                        )
                        ApplicationPasswordCreationResult.Failure(payload.error)
                    }
                }
            }
        }
    }

    /**
     * A 404 means the store has no application passwords route, unless the body is an unexpected page, like a
     * firewall's block page.
     */
    private fun BaseNetworkError.meansApplicationPasswordsNotSupported(statusCode: Int?, errorCode: String?) =
        statusCode == NOT_FOUND && unexpectedStoreResponse == null ||
            errorCode == APPLICATION_PASSWORDS_DISABLED_ERROR_CODE ||
            errorCode == APPLICATION_PASSWORDS_DISABLED_USER_ERROR_CODE

    suspend fun deleteApplicationCredentials(
        site: SiteModel
    ): ApplicationPasswordDeletionResult {
        val credentials = try {
            applicationPasswordsStore.getCredentials(site)
        } catch (e: GeneralSecurityException) {
            applicationPasswordsStore.deleteCredentials(site)
            return ApplicationPasswordDeletionResult.Failure(e.toKeystoreError())
        }
        if (credentials == null) return ApplicationPasswordDeletionResult.Success

        val payload = wpApiApplicationPasswordsRestClient.deleteApplicationPassword(
            site = site,
            credentials = credentials
        )

        return payload.toResult().also {
            when (it) {
                is ApplicationPasswordDeletionResult.Success -> {
                    appLogWrapper.d(AppLog.T.MAIN, "Application password deleted")
                    deleteLocalApplicationPassword(site, credentials)
                    forgetCachedValidity()
                }

                is ApplicationPasswordDeletionResult.Failure -> {
                    appLogWrapper.w(
                        AppLog.T.MAIN, "Application password deletion failed, error: " +
                                "${it.error.type} ${it.error.message}\n" +
                                "${it.error.volleyError?.toString()}"
                    )
                }
            }
        }
    }

    fun deleteLocalApplicationPassword(site: SiteModel, credentials: ApplicationPasswordCredentials) {
        if (applicationPasswordsStore.getCredentials(site) == credentials) {
            applicationPasswordsStore.deleteCredentials(site)
        }
    }

    private suspend fun deleteConflictedApplicationPassword(
        site: SiteModel
    ): ApplicationPasswordDeletionResult {
        suspend fun fetchApplicationPasswordUUID(
            site: SiteModel
        ): ApplicationPasswordUUIDFetchPayload {
            return if (site.origin == SiteModel.ORIGIN_WPCOM_REST) {
                jetpackApplicationPasswordsRestClient.fetchApplicationPasswordUUID(site, applicationName)
            } else {
                wpApiApplicationPasswordsRestClient.fetchApplicationPasswordUUID(site, applicationName)
            }
        }

        val uuid = fetchApplicationPasswordUUID(site).let {
            if (it.isError) return ApplicationPasswordDeletionResult.Failure(it.error)
            it.uuid
        }

        val result = if (site.origin == SiteModel.ORIGIN_WPCOM_REST) {
            jetpackApplicationPasswordsRestClient.deleteApplicationPassword(
                site = site,
                uuid = uuid
            )
        } else {
            wpApiApplicationPasswordsRestClient.deleteApplicationPassword(
                site = site,
                uuid = uuid
            )
        }

        return result.toResult().also {
            if (it is ApplicationPasswordDeletionResult.Failure) {
                appLogWrapper.w(
                    AppLog.T.MAIN, "Conflicted application password deletion failed, error: " +
                        "${it.error.type} ${it.error.message}\n" +
                        "${it.error.volleyError?.toString()}"
                )
            } else {
                appLogWrapper.d(AppLog.T.MAIN, "Conflicted application password deleted")
            }
        }
    }

    private fun GeneralSecurityException.toKeystoreError(): WPAPINetworkError {
        appLogWrapper.e(MAIN, "Error setting up Application Passwords encryption: $this")
        return WPAPINetworkError(
            // Some screens show this message to merchants, so it must not contain the exception's text
            baseError = BaseNetworkError(GenericErrorType.UNKNOWN, ""),
            errorCode = ApplicationPasswordsStore.APPLICATION_PASSWORDS_KEYSTORE_ENCRYPTION_ERROR
        )
    }

    private fun ApplicationPasswordDeletionPayload.toResult(): ApplicationPasswordDeletionResult =
        if (isError) {
            ApplicationPasswordDeletionResult.Failure(error)
        } else if (isDeleted) {
            ApplicationPasswordDeletionResult.Success
        } else {
            ApplicationPasswordDeletionResult.Failure(
                BaseNetworkError(
                    GenericErrorType.UNKNOWN,
                    "Deletion not confirmed by API"
                )
            )
        }

    private data class CachedValidation(
        val localSiteId: Int,
        val credentials: ApplicationPasswordCredentials,
        val validity: ApplicationPasswordValidity,
        /** When the check came back, not when it started — a slow check must not shorten the window. */
        val checkedAt: Long
    ) {
        fun matches(site: SiteModel, credentials: ApplicationPasswordCredentials) =
            localSiteId == site.id && this.credentials == credentials
    }

    private data class ValidationOutcome(
        val validity: ApplicationPasswordValidity,
        val fromCache: Boolean
    )

    private data class FailedCreation(
        val error: BaseNetworkError,
        val failedAt: Long,
        val cooldownMs: Long
    )

    companion object {
        private const val VALIDATION_RESULT_TTL_MS = 10_000L
        private const val INITIAL_COOLDOWN_MS = 10_000L
        private const val MAX_COOLDOWN_MS = 60 * 60 * 1_000L
        const val APPLICATION_PASSWORDS_DISABLED_ERROR_CODE = "application_passwords_disabled"
        const val APPLICATION_PASSWORDS_DISABLED_USER_ERROR_CODE = "application_passwords_disabled_for_user"
    }
}
