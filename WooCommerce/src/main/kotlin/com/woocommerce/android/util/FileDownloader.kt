package com.woocommerce.android.util

import com.woocommerce.android.extensions.toWebUrlOrNull
import com.woocommerce.android.util.WooLog.T
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.io.InterruptedIOException
import javax.inject.Inject

class FileDownloader @Inject constructor(
    private val dispatchers: CoroutineDispatchers
) {
    /**
     * Download the content of the specified http(s) url to the [destinationFile]
     *
     * @return true if the download succeeded and false otherwise
     */
    suspend fun downloadFile(url: String, destinationFile: File): Boolean {
        return try {
            if (destinationFile.exists()) destinationFile.delete()
            val webUrl = requireNotNull(url.toWebUrlOrNull()) { "Unsupported url" }
            runInterruptible(dispatchers.io) {
                webUrl.openConnection().inputStream.use { inputStream ->
                    destinationFile.outputStream().use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                true
            }
        } catch (e: InterruptedIOException) {
            WooLog.d(T.UTILS, "Downloading file cancelled")
            destinationFile.delete()
            false
        } catch (e: Exception) {
            WooLog.e(T.UTILS, "Downloading file failed", e)
            destinationFile.delete()
            false
        }
    }
}
