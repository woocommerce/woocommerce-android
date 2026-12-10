package com.woocommerce.android.ui.abilities.domain

import android.content.Context
import com.woocommerce.android.media.FileUtils
import com.woocommerce.android.util.Base64Decoder
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SaveAbilityFileTest : BaseUnitTest() {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val appContext: Context = mock()
    private val base64Decoder: Base64Decoder = mock()
    private val saveAbilityFile = SaveAbilityFile(
        appContext = appContext,
        dispatchers = coroutinesTestRule.testDispatchers,
        fileUtils = FileUtils(),
        base64Decoder = base64Decoder,
    )

    @Before
    fun setUp() {
        whenever(appContext.getExternalFilesDir(anyOrNull())).thenReturn(temporaryFolder.root)
        whenever(base64Decoder.decode(CONTENT_BASE64, 0)).thenReturn(CONTENT)
    }

    @Test
    fun `given happy path, when invoke, then saves the decoded content in the storage dir`() = testBlocking {
        // WHEN
        val saved = saveAbilityFile(givenFile(filename = "INV-2026-0001.pdf"))

        // THEN
        assertThat(saved).isNotNull
        assertThat(saved!!.parentFile).isEqualTo(temporaryFolder.root)
        assertThat(saved.readBytes()).isEqualTo(CONTENT)
    }

    @Test
    fun `given happy path, when invoke, then names the file after the filename`() = testBlocking {
        // WHEN
        val saved = saveAbilityFile(givenFile(filename = "INV-2026-0001.pdf"))

        // THEN
        assertThat(saved!!.name).startsWith("INV-2026-0001_").endsWith(".pdf")
    }

    @Test
    fun `given a filename with path characters, when invoke, then strips them and stays in the storage dir`() =
        testBlocking {
            // WHEN
            val saved = saveAbilityFile(givenFile(filename = "../../INV/2026/0001.pdf"))

            // THEN
            assertThat(saved!!.parentFile).isEqualTo(temporaryFolder.root)
            assertThat(saved.name).startsWith("INV20260001_").endsWith(".pdf")
        }

    @Test
    fun `given a filename shorter than 3 characters, when invoke, then uses the default prefix`() = testBlocking {
        // WHEN
        val saved = saveAbilityFile(givenFile(filename = "a.pdf"))

        // THEN
        assertThat(saved!!.name).startsWith("ability_").endsWith(".pdf")
    }

    @Test
    fun `given a filename without extension, when invoke, then uses pdf`() = testBlocking {
        // WHEN
        val saved = saveAbilityFile(givenFile(filename = "invoice"))

        // THEN
        assertThat(saved!!.name).startsWith("invoice_").endsWith(".pdf")
    }

    @Test
    fun `given no filename, when invoke, then uses the default prefix and pdf`() = testBlocking {
        // WHEN
        val saved = saveAbilityFile(givenFile(filename = null))

        // THEN
        assertThat(saved!!.name).startsWith("ability_").endsWith(".pdf")
    }

    @Test
    fun `given bad base64 content, when invoke, then returns null`() = testBlocking {
        // GIVEN
        whenever(base64Decoder.decode(any<String>(), any())).thenThrow(IllegalArgumentException("bad base-64"))

        // WHEN
        val saved = saveAbilityFile(givenFile(filename = "INV-2026-0001.pdf"))

        // THEN
        assertThat(saved).isNull()
        assertThat(temporaryFolder.root.listFiles()).isEmpty()
    }

    @Test
    fun `given no external storage dir, when invoke, then returns null`() = testBlocking {
        // GIVEN
        whenever(appContext.getExternalFilesDir(anyOrNull())).thenReturn(null)

        // WHEN
        val saved = saveAbilityFile(givenFile(filename = "INV-2026-0001.pdf"))

        // THEN
        assertThat(saved).isNull()
    }

    private fun givenFile(filename: String?) = AbilityFile(
        filename = filename,
        mimeType = "application/pdf",
        contentBase64 = CONTENT_BASE64,
    )

    private companion object {
        const val CONTENT_BASE64 = "JVBERi0="
        val CONTENT = "%PDF-".toByteArray()
    }
}
