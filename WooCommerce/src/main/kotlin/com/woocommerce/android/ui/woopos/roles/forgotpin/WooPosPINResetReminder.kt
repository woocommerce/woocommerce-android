package com.woocommerce.android.ui.woopos.roles.forgotpin

import android.content.Context
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.common.UserEligibilityFetcher
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.siteIdHash
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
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

@Singleton
class WooPosPINResetReminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val selectedSite: SelectedSite,
    private val accountRepository: AccountRepository,
    private val pinStore: WooPosLocalPINStore,
    private val dispatchers: CoroutineDispatchers,
    private val userEligibilityFetcher: UserEligibilityFetcher,
) {
    @ConsistentCopyVisibility
    data class Pending internal constructor(internal val key: String)

    private val mutex = Mutex()
    private val file by lazy { File(context.noBackupFilesDir, FILE_NAME) }

    suspend fun savePending(): Pending? {
        val key = selectedSite.getOrNull()?.reminderKeys()?.firstOrNull() ?: return null
        return mutex.withLock {
            if (!updateFile { it + key }) return@withLock null
            Pending(key)
        }
    }

    suspend fun removePending(reminder: Pending) {
        mutex.withLock { updateFile { it - reminder.key } }
    }

    suspend fun findPending(): Pending? {
        val site = selectedSite.getOrNull() ?: return null
        val key = findSavedKey(site.reminderKeys()) ?: return null
        val hasAdminPIN = pinStore.getPINs(site.id).map { WooPosLocalRole.ADMIN in it }.getOrElse { return null }
        val pending = Pending(key)
        return when {
            !isCurrent(pending) || !hasPendingReminder(key) -> null
            hasAdminPIN -> {
                consume(pending)
                null
            }
            else -> pending
        }
    }

    internal suspend fun isCurrent(reminder: Pending): Boolean =
        selectedSite.getOrNull()?.reminderKeys()?.contains(reminder.key) == true

    suspend fun consume(reminder: Pending): Boolean = withContext(NonCancellable) {
        mutex.withLock {
            val keys = selectedSite.getOrNull()?.reminderKeys().orEmpty()
            reminder.key in keys && updateFile { it - keys }
        }
    }

    private suspend fun hasPendingReminder(key: String): Boolean = mutex.withLock { key in read() }

    private suspend fun findSavedKey(keys: List<String>): String? {
        if (keys.isEmpty()) return null
        return mutex.withLock {
            val savedKeys = read()
            keys.firstOrNull(savedKeys::contains)
        }
    }

    private suspend fun SiteModel.reminderKeys(): List<String> {
        val wpComUserId = accountRepository.getUserAccount()?.userId
        val keys = if (wpComUserId != null) {
            val siteId = remoteId().value.takeIf { it != 0L } ?: return emptyList()
            listOf("wpcom:$wpComUserId:${siteIdHash(siteId)}")
        } else {
            siteCredentialKeys()
        }
        return keys.map { sha256("$KEY_PREFIX$it") }
    }

    private suspend fun SiteModel.siteCredentialKeys(): List<String> {
        val login = username?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val store = canonicalStoreUrl(url) ?: return emptyList()
        val userId = cachedUserId(login)
        val isCurrentSite = selectedSite.getOrNull()?.matchesSiteCredentials(id, login, store) == true
        if (!isCurrentSite || accountRepository.getUserAccount() != null) return emptyList()

        return listOfNotNull(userId?.let { "site-user:$it:$store" }, "site:$login:$store")
    }

    private fun SiteModel.matchesSiteCredentials(siteId: Int, login: String, store: String): Boolean =
        id == siteId && username?.trim()?.lowercase() == login && canonicalStoreUrl(url) == store

    private suspend fun SiteModel.cachedUserId(login: String): Long? = try {
        userEligibilityFetcher.getUser(this)
            ?.takeIf { login.equals(it.username.trim(), ignoreCase = true) || login.equals(it.email.trim(), true) }
            ?.id?.takeIf { it > 0L }
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        WooLog.e(WooLog.T.POS, "Unable to read the cached site user: ${e.javaClass.simpleName}")
        null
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
                val previous = readFile()
                val keys = transform(previous)
                if (keys == previous) return@withContext true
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
