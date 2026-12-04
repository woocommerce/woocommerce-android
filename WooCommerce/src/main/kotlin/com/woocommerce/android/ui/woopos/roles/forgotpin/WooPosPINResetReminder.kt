package com.woocommerce.android.ui.woopos.roles.forgotpin

import android.content.Context
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.pairingIdentity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.model.SiteModel
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers which account and store signed out through Forgot PIN, so POS can remind that store to set up
 * PIN protection again. Kept outside the storage that logout clears and outside backups; only hashes are stored.
 */
@Singleton
class WooPosPINResetReminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val selectedSite: SelectedSite,
    private val accountRepository: AccountRepository,
    private val pinStore: WooPosLocalPINStore,
    private val dispatchers: CoroutineDispatchers,
) {
    private val mutex = Mutex()
    private val file by lazy { File(context.noBackupFilesDir, FILE_NAME) }

    /** Returns the recorded key, or null when the current account and store can't be identified or saved. */
    suspend fun record(): String? {
        val key = selectedSite.getOrNull()?.reminderKey() ?: return null
        return key.takeIf { update { it + key } }
    }

    suspend fun withdraw(key: String) {
        update { it - key }
    }

    /** True when the current account and store signed out through Forgot PIN and still have no Admin PIN. */
    suspend fun isDue(): Boolean {
        val site = selectedSite.getOrNull()
        val key = site?.reminderKey()
        if (site == null || key == null || key !in read()) return false
        val hasAdminPIN = pinStore.getPINs(site.id).map { WooPosLocalRole.ADMIN in it }.getOrElse { return false }
        if (hasAdminPIN) withdraw(key)
        return !hasAdminPIN
    }

    suspend fun acknowledge() {
        selectedSite.getOrNull()?.reminderKey()?.let { withdraw(it) }
    }

    // WordPress.com logins match by account and site ID; site credential logins by login name and store URL.
    private fun SiteModel.reminderKey(): String? {
        val wpComAccount = accountRepository.getUserAccount()
        val key = if (wpComAccount != null) {
            val store = pairingIdentity()?.siteHash ?: return null
            "wpcom:${wpComAccount.userId}:$store"
        } else {
            val login = username?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
            val store = canonicalStoreUrl(url) ?: return null
            "site:$login:$store"
        }
        return sha256("$KEY_PREFIX$key")
    }

    private fun canonicalStoreUrl(url: String?): String? = runCatching {
        val uri = URI(url?.trim().orEmpty())
        val scheme = uri.scheme?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val host = uri.host?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val port = if (uri.port == -1) "" else ":${uri.port}"
        "$scheme://$host$port${uri.path.orEmpty().trimEnd('/')}"
    }.getOrNull()

    private suspend fun read(): Set<String> = mutex.withLock {
        withContext(dispatchers.io) {
            try {
                readFile()
            } catch (e: IOException) {
                WooLog.e(WooLog.T.POS, "Unable to read the PIN reset reminder: ${e.javaClass.simpleName}")
                emptySet()
            }
        }
    }

    private suspend fun update(transform: (Set<String>) -> Set<String>): Boolean = mutex.withLock {
        withContext(dispatchers.io) {
            try {
                val keys = transform(readFile())
                val temporary = File(file.path + ".tmp")
                temporary.writeText(keys.joinToString(separator = "\n"))
                if (!temporary.renameTo(file)) throw IOException("Unable to replace the PIN reset reminder")
                true
            } catch (e: IOException) {
                WooLog.e(WooLog.T.POS, "Unable to save the PIN reset reminder: ${e.javaClass.simpleName}")
                false
            }
        }
    }

    // A failed read must fail the update too, so other stores' reminders are not overwritten.
    private fun readFile(): Set<String> =
        if (file.exists()) file.readLines().filter { it.isNotBlank() }.toSet() else emptySet()

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { "%02x".format(it) }

    private companion object {
        const val FILE_NAME = "woopos-pin-reset-reminder"
        const val KEY_PREFIX = "woopos-pin-reset-v1:"
    }
}
