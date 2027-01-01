package com.woocommerce.android.media

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.woocommerce.android.util.CoroutineDispatchers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Keeps only the images another app is allowed to hand to us.
 */
class SharedImagesFilter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: CoroutineDispatchers
) {
    suspend operator fun invoke(uris: List<String>): List<String> = withContext(dispatchers.io) {
        uris.filter {
            val uri = it.toUri()
            uri.isContentFromAnotherApp(context) &&
                context.contentResolver.getType(uri)?.startsWith("image/") == true
        }
    }
}

/**
 * We can read our own private files, so a URI received from another app must never point back at them.
 */
fun Uri.isContentFromAnotherApp(context: Context): Boolean {
    if (scheme != ContentResolver.SCHEME_CONTENT) return false
    // The authority can carry a user ID prefix, e.g. "0@com.example.provider"
    val providerAuthority = authority?.substringAfterLast('@')
    if (providerAuthority.isNullOrEmpty()) return false
    val provider = context.packageManager.resolveContentProvider(providerAuthority, 0)
    return provider?.packageName != context.packageName
}
