package com.woocommerce.android.media

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.FileNotFoundException

@RunWith(RobolectricTestRunner::class)
class ExternalMediaCopierTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val mediaUri = Uri.parse("content://$AUTHORITY/1")
    private val mediaDirectory = File(context.cacheDir, "external_media")
    private lateinit var provider: FakeMediaProvider

    @Before
    fun setup() {
        provider = Robolectric.buildContentProvider(FakeMediaProvider::class.java).create(AUTHORITY).get()
        provider.source = temporaryFolder.newFile().apply { writeText(CONTENT) }
    }

    @Test
    fun `given a plain display name, when media is copied, then the name and content are kept`() {
        provider.displayName = "photo.jpg"

        val copy = copy()

        assertThat(copy?.name).isEqualTo("photo.jpg")
        assertThat(copy?.readText()).isEqualTo(CONTENT)
    }

    @Test
    fun `given a display name with a path, when media is copied, then nothing is written outside the media folder`() {
        val names = listOf(
            "../shared_prefs/planted.xml",
            "../../planted.xml",
            "/planted.xml",
            "${context.dataDir}/files/planted.xml",
            "nested/../../files/planted.xml",
        )
        File(context.dataDir, "shared_prefs").mkdirs()
        val filesBefore = filesOutsideMediaDirectory()

        names.forEach { name ->
            provider.displayName = name

            val copy = copy()

            assertThat(copy?.canonicalPath).describedAs(name).startsWith(mediaDirectory.canonicalPath + "/")
            assertThat(copy?.name).describedAs(name).startsWith("planted").endsWith(".xml")
        }
        assertThat(filesOutsideMediaDirectory()).isEqualTo(filesBefore)
    }

    @Test
    fun `given a display name that is not a file name, when media is copied, then a generated name is used`() {
        listOf(null, "", " ", ".", "..", "/", "../", "foo/..").forEach { name ->
            provider.displayName = name

            val copy = copy()

            assertThat(copy?.name).describedAs("name: $name").startsWith("wp-")
            assertThat(copy?.canonicalPath).startsWith(mediaDirectory.canonicalPath + "/")
        }
    }

    @Test
    fun `given the name is taken, when media is copied, then the copy is numbered and the first one is kept`() {
        provider.displayName = "Screenshot at 10.30.45.png"
        val first = copy()
        provider.source.writeText("other content")

        val second = copy()

        assertThat(first?.name).isEqualTo("Screenshot at 10.30.45.png")
        assertThat(second?.name).isEqualTo("Screenshot at 10.30.45-1.png")
        assertThat(first?.readText()).isEqualTo(CONTENT)
        assertThat(second?.readText()).isEqualTo("other content")
    }

    @Test
    fun `given a file uri, when media is copied, then the content is copied to a generated name`() {
        val copy = ExternalMediaCopier.copyToCache(context, Uri.fromFile(provider.source))?.toFile()

        assertThat(copy?.name).startsWith("wp-")
        assertThat(copy?.readText()).isEqualTo(CONTENT)
    }

    @Test
    fun `given the media can't be opened, when media is copied, then null is returned`() {
        provider.displayName = "photo.jpg"
        provider.source.delete()

        assertThat(copy()).isNull()
    }

    private fun copy() = ExternalMediaCopier.copyToCache(context, mediaUri)?.toFile()

    private fun Uri.toFile() = File(checkNotNull(path))

    private fun filesOutsideMediaDirectory() = context.dataDir.walkTopDown()
        .onEnter { it != mediaDirectory }
        .filter { it.isFile }
        .toSet()

    class FakeMediaProvider : ContentProvider() {
        var displayName: String? = null
        lateinit var source: File

        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(displayName)) }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (!source.exists()) throw FileNotFoundException()
            return ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun getType(uri: Uri) = "image/jpeg"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?
        ) = 0
    }

    private companion object {
        const val AUTHORITY = "com.example.media"
        const val CONTENT = "image content"
    }
}
