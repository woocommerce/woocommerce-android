package org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords

import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError

internal sealed interface ApplicationPasswordCreationResult {
    data class Existing(
        val credentials: ApplicationPasswordCredentials
    ) : ApplicationPasswordCreationResult

    data class Created(
        val credentials: ApplicationPasswordCredentials
    ) : ApplicationPasswordCreationResult

    data class NotSupported(val originalError: BaseNetworkError) : ApplicationPasswordCreationResult
    data class Failure(val error: BaseNetworkError) : ApplicationPasswordCreationResult
}

internal sealed interface ApplicationPasswordValidity {
    data object Valid : ApplicationPasswordValidity
    data object Invalid : ApplicationPasswordValidity

    /** The site doesn't offer application passwords for this user, so the feature is unavailable. */
    data class FeatureUnavailable(val error: WPAPINetworkError) : ApplicationPasswordValidity

    /** The site rejected the request with a plugin-specific error, so the saved password is kept. */
    data object Rejected : ApplicationPasswordValidity

    /** The check itself couldn't be completed, so the credentials' state is undetermined. */
    data object Unknown : ApplicationPasswordValidity
}

internal sealed interface ApplicationPasswordDeletionResult {
    object Success : ApplicationPasswordDeletionResult
    data class Failure(val error: BaseNetworkError) : ApplicationPasswordDeletionResult
}
