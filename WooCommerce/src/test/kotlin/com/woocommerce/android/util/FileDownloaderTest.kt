package com.woocommerce.android.util

import com.sun.net.httpserver.HttpServer
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress

@ExperimentalCoroutinesApi
class FileDownloaderTest : BaseUnitTest() {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val sut = FileDownloader(coroutinesTestRule.testDispatchers)

    @Test
    fun `given web url, when downloading file, then content is saved to destination`() = testBlocking {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/receipt") { exchange ->
            val body = CONTENT.toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val destination = temporaryFolder.newFile()

            val result = sut.downloadFile("http://127.0.0.1:${server.address.port}/receipt", destination)

            assertThat(result).isTrue()
            assertThat(destination).hasContent(CONTENT)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `given url with unsupported scheme, when downloading file, then download fails`() = testBlocking {
        val source = temporaryFolder.newFile().apply { writeText(CONTENT) }
        val urls = listOf(
            "file://${source.absolutePath}",
            "FILE://${source.absolutePath}",
            " file:${source.absolutePath}",
            "url:file:${source.absolutePath}",
        )

        urls.forEach { url ->
            val destination = File(temporaryFolder.root, "destination")

            val result = sut.downloadFile(url, destination)

            assertThat(result).describedAs(url).isFalse()
            assertThat(destination).describedAs(url).doesNotExist()
        }
    }

    @Test
    fun `given malformed url, when downloading file, then download fails`() = testBlocking {
        val destination = File(temporaryFolder.root, "destination")

        val result = sut.downloadFile("not a url", destination)

        assertThat(result).isFalse()
        assertThat(destination).doesNotExist()
    }

    private companion object {
        const val CONTENT = "content"
    }
}
