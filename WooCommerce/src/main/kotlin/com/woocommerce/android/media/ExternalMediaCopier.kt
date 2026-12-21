package com.woocommerce.android.media

import android.content.Context
import android.net.Uri
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.WooLog.T
import org.wordpress.android.util.MediaUtils
import org.wordpress.android.util.UrlUtils
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL

/**
 * Copies media into its own folder in the app's cache.
 *
 * Use this instead of [MediaUtils.downloadExternalMedia]. The display name comes from the app that provides the media,
 * so only its last path segment is used, and the copy always stays inside the folder.
 */
object ExternalMediaCopier {
    private const val DIRECTORY_NAME = "external_media"

    /**
     * @return a file [Uri] for the copy, or null if the copy failed
     */
    fun copyToCache(context: Context, uri: Uri): Uri? =
        try {
            openInputStream(context, uri)?.use { input ->
                val directory = File(context.cacheDir, DIRECTORY_NAME).apply { mkdirs() }
                val file = createUniqueFile(directory, getFileName(context, uri))
                input.copyToOrDelete(file)
                Uri.fromFile(file)
            }
        } catch (e: IOException) {
            WooLog.e(T.MEDIA, "Can't copy the media at: $uri", e)
            null
        }

    private fun openInputStream(context: Context, uri: Uri): InputStream? =
        if (uri.scheme == "content") {
            context.contentResolver.openInputStream(uri)
        } else {
            URL(uri.toString()).openStream()
        }

    private fun getFileName(context: Context, uri: Uri): String =
        MediaUtils.getFilenameFromURI(context, uri)
            ?.let { File(it).name }
            ?.takeUnless { it.isBlank() || it == "." || it == ".." }
            ?: MediaUtils.generateTimeStampedFileName(UrlUtils.getUrlMimeType(uri.toString()))

    private fun createUniqueFile(directory: File, name: String): File {
        val original = File(directory, name)
        if (original.canonicalFile.parentFile != directory.canonicalFile) {
            throw IOException("The file name resolves outside the media folder")
        }
        val extension = original.extension.let { if (it.isEmpty()) "" else ".$it" }
        return generateSequence(0) { it + 1 }
            .map { if (it == 0) original else File(directory, "${original.nameWithoutExtension}-$it$extension") }
            .first { it.createNewFile() }
    }

    private fun InputStream.copyToOrDelete(file: File) {
        try {
            file.outputStream().use { copyTo(it) }
        } catch (e: IOException) {
            file.delete()
            throw e
        }
    }
}
