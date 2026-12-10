package com.woocommerce.android.ui.abilities.domain

import android.content.Context
import android.os.Environment
import com.woocommerce.android.media.FileUtils
import com.woocommerce.android.util.Base64Decoder
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * Saves a base64 file from an ability result to the app's external Documents folder, like shipping labels.
 */
class SaveAbilityFile @Inject constructor(
    private val appContext: Context,
    private val dispatchers: CoroutineDispatchers,
    private val fileUtils: FileUtils,
    private val base64Decoder: Base64Decoder,
) {
    suspend operator fun invoke(file: AbilityFile): File? = withContext(dispatchers.io) {
        val storageDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: return@withContext null
        val content = try {
            base64Decoder.decode(file.contentBase64, 0)
        } catch (e: IllegalArgumentException) {
            WooLog.e(WooLog.T.UTILS, "Unable to decode the ability file", e)
            return@withContext null
        }
        fileUtils.createTempTimeStampedFile(
            storageDir = storageDir,
            prefix = prefixOf(file.filename),
            fileExtension = extensionOf(file.filename),
        )?.let { fileUtils.writeContentToFile(file = it, content = content) }
    }

    private fun prefixOf(filename: String?): String = filename
        ?.substringBeforeLast('.')
        ?.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        ?.take(MAX_PREFIX_LENGTH)
        ?.takeIf { it.length >= MIN_PREFIX_LENGTH }
        ?: DEFAULT_PREFIX

    private fun extensionOf(filename: String?): String = filename
        ?.substringAfterLast('.', missingDelimiterValue = "")
        ?.filter { it.isLetterOrDigit() }
        ?.lowercase()
        ?.takeIf { it.isNotEmpty() }
        ?: DEFAULT_EXTENSION

    private companion object {
        // File.createTempFile needs a prefix of at least 3 characters.
        const val MIN_PREFIX_LENGTH = 3
        const val MAX_PREFIX_LENGTH = 40
        const val DEFAULT_PREFIX = "ability"
        const val DEFAULT_EXTENSION = "pdf"
    }
}
