package org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords

import android.content.SharedPreferences
import dagger.Lazy
import org.wordpress.android.fluxc.logging.FluxCCrashLogger
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.util.AppLog
import org.wordpress.android.util.UrlUtils
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApplicationPasswordsStore @Inject internal constructor(
    private val preferences: ApplicationPasswordsPreferences,
    private val crashLogger: Lazy<FluxCCrashLogger>
) {
    companion object {
        private const val USERNAME_PREFERENCE_KEY_PREFIX = "username_"
        private const val PASSWORD_PREFERENCE_KEY_PREFIX = "app_password_"
        private const val UUID_PREFERENCE_KEY_PREFIX = "app_password_uuid_"
        const val APPLICATION_PASSWORDS_KEYSTORE_ENCRYPTION_ERROR = "application_passwords_keystore_encryption_error"
    }

    private val encryptedPreferences by lazy {
        initEncryptedPrefs()
    }

    private val sentReports = mutableSetOf<String>()

    fun hasCredentials(site: SiteModel): Boolean = try {
        getCredentials(site) != null
    } catch (e: GeneralSecurityException) {
        AppLog.e(AppLog.T.MAIN, "Can't read the application password", e)
        false
    }

    @Synchronized
    internal fun getCredentials(site: SiteModel): ApplicationPasswordCredentials? {
        val username = encryptedPreferences.getString(site.usernamePrefKey, null)
        val password = encryptedPreferences.getString(site.passwordPrefKey, null)
        val uuid = encryptedPreferences.getString(site.uuidPrefKey, null)

        return when {
            site.username != username && !site.isUsingWpComRestApi -> null
            username != null && password != null ->
                ApplicationPasswordCredentials(
                    userName = username,
                    password = password,
                    uuid = uuid
                )
            else -> null
        }
    }

    @Synchronized
    fun saveCredentials(site: SiteModel, credentials: ApplicationPasswordCredentials) {
        encryptedPreferences.edit()
            .putString(site.usernamePrefKey, credentials.userName)
            .putString(site.passwordPrefKey, credentials.password)
            .putString(site.uuidPrefKey, credentials.uuid)
            .apply()
    }

    @Synchronized
    fun deleteCredentials(site: SiteModel) {
        val encryptedPreferences = try {
            encryptedPreferences
        } catch (e: GeneralSecurityException) {
            AppLog.e(AppLog.T.MAIN, "Can't open the encrypted preferences, delete the whole file", e)
            preferences.deleteFile()
            return
        }
        encryptedPreferences.edit()
            .remove(site.usernamePrefKey)
            .remove(site.passwordPrefKey)
            .remove(site.uuidPrefKey)
            .apply()
    }

    @Suppress("TooGenericExceptionCaught")
    private fun initEncryptedPrefs(): SharedPreferences = try {
        openOrRecoverPrefs()
    } catch (e: Exception) {
        reportOnce("Can't open the application passwords file", e)
        // A failing Keystore also throws unchecked exceptions
        throw e as? GeneralSecurityException ?: GeneralSecurityException(e)
    }

    /**
     * The file can't be decrypted after being restored from a backup, because the master key isn't part of the backup.
     * The documentation recommends excluding the file from auto backup, but since the file is defined in an internal
     * library, adding to the backup rules and maintaining them won't be straightforward. So we delete it and create a
     * new one, but only when the device's Keystore works, otherwise we would lose credentials that are still valid.
     */
    private fun openOrRecoverPrefs(): SharedPreferences {
        tryOpenPrefs().onSuccess { return it }
        preferences.checkKeystoreWorks()
        val error = tryOpenPrefs().fold(onSuccess = { return it }, onFailure = { it })

        AppLog.w(AppLog.T.MAIN, "Can't decrypt the encrypted preferences, delete them and create new ones")
        reportOnce("Recreating the application passwords file", error)
        preferences.deleteFileAndMasterKey()
        return preferences.open()
    }

    @Suppress("TooGenericExceptionCaught")
    private fun tryOpenPrefs(): Result<SharedPreferences> = try {
        Result.success(preferences.open())
    } catch (e: Exception) {
        AppLog.w(AppLog.T.MAIN, "Can't open the encrypted preferences: $e")
        Result.failure(e)
    }

    /**
     * While the Keystore is failing every request tries to open the file again, so each report is sent only once per
     * app process.
     */
    private fun reportOnce(message: String, error: Throwable) {
        if (sentReports.add(message)) {
            crashLogger.get().sendReport(error, emptyMap(), message)
        }
    }

    private val SiteModel.domainName
        get() = UrlUtils.removeScheme(url).trim('/')

    private val SiteModel.usernamePrefKey
        get() = "$USERNAME_PREFERENCE_KEY_PREFIX$domainName"

    private val SiteModel.passwordPrefKey
        get() = "$PASSWORD_PREFERENCE_KEY_PREFIX$domainName"

    private val SiteModel.uuidPrefKey
        get() = "$UUID_PREFERENCE_KEY_PREFIX$domainName"
}
