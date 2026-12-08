package com.woocommerce.android.ui.woopos.roles.forgotpin

import android.content.Context
import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.siteIdHash
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.model.SiteModel
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WooPosPINResetReminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val selectedSite: SelectedSite,
    private val accountRepository: AccountRepository,
    private val pinStore: WooPosLocalPINStore,
    private val dispatchers: CoroutineDispatchers,
    @AppCoroutineScope private val appCoroutineScope: CoroutineScope,
) {
    @ConsistentCopyVisibility
    data class Pending internal constructor(internal val key: String)

    private val mutex = Mutex()
    private val file by lazy { File(context.noBackupFilesDir, FILE_NAME) }
    private val isSeenKeyRemoved = ConcurrentHashMap<String, Boolean>()

    suspend fun savePending(): Pending? {
        val key = selectedSite.getOrNull()?.reminderKey() ?: return null
        return mutex.withLock {
            if (!updateFile { it + key }) return@withLock null
            isSeenKeyRemoved.remove(key)
            Pending(key)
        }
    }

    suspend fun removePending(reminder: Pending) {
        mutex.withLock { updateFile { it - reminder.key } }
    }

    suspend fun findPending(): Pending? {
        val site = selectedSite.getOrNull()
        val key = site?.reminderKey()
        if (site == null || key == null || !hasPendingReminder(key)) return null
        val hasAdminPIN = pinStore.getPINs(site.id).map { WooPosLocalRole.ADMIN in it }.getOrElse { return null }
        if (isSeenKeyRemoved.containsKey(key) || selectedSite.getOrNull()?.reminderKey() != key) return null
        if (hasAdminPIN) markSeen(key)
        return Pending(key).takeUnless { hasAdminPIN }
    }

    internal fun isCurrent(reminder: Pending): Boolean = selectedSite.getOrNull()?.reminderKey() == reminder.key

    fun markShown(reminder: Pending): Boolean {
        if (!isCurrent(reminder)) return false
        markSeen(reminder.key)
        return true
    }

    private fun markSeen(key: String) {
        if (isSeenKeyRemoved.putIfAbsent(key, false) != null) return
        appCoroutineScope.launch { mutex.withLock { removeSeen(key) } }
    }

    private suspend fun hasPendingReminder(key: String): Boolean = mutex.withLock {
        if (isSeenKeyRemoved.containsKey(key)) {
            removeSeen(key)
            false
        } else {
            key in read()
        }
    }

    private suspend fun removeSeen(key: String) {
        if (isSeenKeyRemoved[key] == false && updateFile { it - key }) isSeenKeyRemoved[key] = true
    }

    private fun SiteModel.reminderKey(): String? {
        val wpComAccount = accountRepository.getUserAccount()
        val key = if (wpComAccount != null) {
            val siteId = remoteId().value.takeIf { it != 0L } ?: return null
            val store = siteIdHash(siteId)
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

    private suspend fun read(): Set<String> = withContext(dispatchers.io) {
        try {
            readFile()
        } catch (e: IOException) {
            WooLog.e(WooLog.T.POS, "Unable to read the PIN reset reminder: ${e.javaClass.simpleName}")
            emptySet()
        }
    }

    private suspend fun updateFile(transform: (Set<String>) -> Set<String>): Boolean =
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
