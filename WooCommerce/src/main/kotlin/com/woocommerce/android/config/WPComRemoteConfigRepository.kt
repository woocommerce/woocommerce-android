package com.woocommerce.android.config

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_CODE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_REASON
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_STATUS_CODE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_REMOTE_CONFIG_API_ERROR
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_REMOTE_CONFIG_DECODING
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_REMOTE_CONFIG_HTTP_STATUS
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_REMOTE_CONFIG_UNKNOWN_IDENTIFIER
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.util.BuildConfigWrapper
import com.woocommerce.android.util.WooLog
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComGsonNetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder.Response
import org.wordpress.android.fluxc.network.rest.wpcom.mobile.MobileConfigRestClient
import org.wordpress.android.fluxc.utils.CurrentTimeProvider
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** WPCOM `mobile/config` values, resolved per key as override, then last fetched value, then default. */
@Singleton
class WPComRemoteConfigRepository @Inject constructor(
    private val restClient: MobileConfigRestClient,
    private val appPrefsWrapper: AppPrefsWrapper,
    private val buildConfigWrapper: BuildConfigWrapper,
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
    private val currentTimeProvider: CurrentTimeProvider,
) : RemoteConfigProvider {
    private val isFetching = AtomicBoolean(false)

    @Volatile
    private var lastSuccessfulFetch: Long? = null

    /** The values last fetched for this app version. */
    @Volatile
    var fetchedConfig: Map<String, JsonPrimitive> = loadFetchedConfig()
        private set

    /** Overrides as stored, valid or not. Debug builds only, the same gate as Developer Options. */
    @Volatile
    var overrides: Map<String, JsonPrimitive> = loadOverrides()
        private set

    /** The override, then the fetched value, then the default, skipping values of the wrong type. */
    override fun <T : Any> value(key: RemoteConfigKey<T>): T {
        listOf("override" to overrides, "fetched" to fetchedConfig).forEach { (layer, values) ->
            val value = values[key.wireName] ?: return@forEach
            key.decode(value)?.let { return it }
            WooLog.w(WooLog.T.UTILS, "Remote config ignored $layer value of the wrong type for ${key.wireName}")
        }
        return key.defaultValue
    }

    /** Applies the latest config; any failure keeps the last values. Null on success, busy or throttled. */
    suspend fun refresh(force: Boolean = false): RemoteConfigFetchFailure? {
        if (!isFetching.compareAndSet(false, true)) return null
        return try {
            val now = currentTimeProvider.currentDate().time
            val elapsed = lastSuccessfulFetch?.let { now - it }
            if (!force && elapsed != null && elapsed in 0 until MIN_FETCH_INTERVAL_MS) return null
            fetch(now)?.also { track(it) }
        } finally {
            isFetching.set(false)
        }
    }

    private suspend fun fetch(now: Long): RemoteConfigFetchFailure? {
        val response = restClient.fetchConfig(
            identifier = buildConfigWrapper.applicationId,
            marketingVersion = buildConfigWrapper.versionName
        )
        val config = when (response) {
            is Response.Success -> response.data
            is Response.Error -> return response.error.toFailure()
        }
        appPrefsWrapper.remoteConfigSavedConfig = gson.toJson(SavedConfig(buildConfigWrapper.versionName, config))
        fetchedConfig = config
        lastSuccessfulFetch = now
        return null
    }

    /** Sets one key's override, or removes it when null. */
    fun setOverride(wireName: String, value: JsonPrimitive?) {
        val updated = if (value == null) overrides - wireName else overrides + (wireName to value)
        appPrefsWrapper.remoteConfigOverrides = if (updated.isEmpty()) "" else gson.toJson(updated)
        overrides = loadOverrides()
    }

    fun removeAllOverrides() {
        appPrefsWrapper.remoteConfigOverrides = ""
        overrides = emptyMap()
    }

    private fun track(failure: RemoteConfigFetchFailure) {
        WooLog.i(WooLog.T.UTILS, "Remote config fetch failed: $failure")
        val properties = when (failure) {
            is RemoteConfigFetchFailure.HttpStatus -> mapOf(
                KEY_REASON to VALUE_REMOTE_CONFIG_HTTP_STATUS,
                KEY_STATUS_CODE to failure.statusCode
            )
            RemoteConfigFetchFailure.UnknownIdentifier -> mapOf(KEY_REASON to VALUE_REMOTE_CONFIG_UNKNOWN_IDENTIFIER)
            is RemoteConfigFetchFailure.ApiError -> mapOf(
                KEY_REASON to VALUE_REMOTE_CONFIG_API_ERROR,
                KEY_CODE to failure.code
            )
            RemoteConfigFetchFailure.Decoding -> mapOf(KEY_REASON to VALUE_REMOTE_CONFIG_DECODING)
            RemoteConfigFetchFailure.Other -> return
        }
        analyticsTrackerWrapper.track(AnalyticsEvent.REMOTE_CONFIG_FETCH_FAILED, properties)
    }

    private fun loadOverrides(): Map<String, JsonPrimitive> =
        appPrefsWrapper.remoteConfigOverrides
            .takeIf { buildConfigWrapper.debug && it.isNotEmpty() }
            ?.let { text ->
                runCatching { JsonParser.parseString(text).asJsonObject.entrySet() }
                    .onFailure { WooLog.e(WooLog.T.UTILS, "Could not decode the remote config overrides", it) }
                    .getOrNull()
                    ?.mapNotNull { (key, value) -> (value as? JsonPrimitive)?.let { key to it } }
                    ?.toMap()
            }
            .orEmpty()

    private fun loadFetchedConfig(): Map<String, JsonPrimitive> {
        val saved = runCatching {
            gson.fromJson(appPrefsWrapper.remoteConfigSavedConfig, SavedConfig::class.java)
        }.onFailure { WooLog.e(WooLog.T.UTILS, "Could not decode the saved remote config", it) }.getOrNull()
        // Values saved by another app version may not be meant for this one.
        return saved?.config?.takeIf { saved.appVersion == buildConfigWrapper.versionName }.orEmpty()
    }

    private data class SavedConfig(val appVersion: String, val config: Map<String, JsonPrimitive>?)

    companion object {
        private const val UNKNOWN_IDENTIFIER = "unknown_identifier"

        // A constant, not a remote key, so a bad server value can never stop fetches.
        private const val MIN_FETCH_INTERVAL_MS = 5 * 60 * 1000L
        private val gson = Gson()

        private fun WPComGsonNetworkError.toFailure(): RemoteConfigFetchFailure = when {
            apiError == UNKNOWN_IDENTIFIER -> RemoteConfigFetchFailure.UnknownIdentifier
            apiError.isNotEmpty() -> RemoteConfigFetchFailure.ApiError(apiError)
            type == GenericErrorType.PARSE_ERROR -> RemoteConfigFetchFailure.Decoding
            else -> volleyError?.networkResponse?.statusCode?.let { RemoteConfigFetchFailure.HttpStatus(it) }
                ?: RemoteConfigFetchFailure.Other
        }
    }
}

sealed interface RemoteConfigFetchFailure {
    data class HttpStatus(val statusCode: Int) : RemoteConfigFetchFailure
    data object UnknownIdentifier : RemoteConfigFetchFailure
    data class ApiError(val code: String) : RemoteConfigFetchFailure
    data object Decoding : RemoteConfigFetchFailure

    /** Connectivity and any other error not worth reporting. */
    data object Other : RemoteConfigFetchFailure
}
