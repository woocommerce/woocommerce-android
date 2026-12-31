package org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.wordpress.android.fluxc.logging.FluxCCrashLogger
import org.wordpress.android.fluxc.model.SiteModel
import java.security.GeneralSecurityException
import java.security.ProviderException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class ApplicationPasswordsStoreTest {
    private val site = SiteModel().apply {
        username = "username"
        url = "https://test-site.com"
    }
    private val credentials = ApplicationPasswordCredentials("username", "password", "uuid")
    private val savedPrefs = prefs("saved")
    private val newPrefs = prefs("new")
    private val keystoreError = GeneralSecurityException("Keystore key generation failed")
    private val preferences: ApplicationPasswordsPreferences = mock()

    private val crashLogger: FluxCCrashLogger = mock()

    private val sut = ApplicationPasswordsStore(preferences) { crashLogger }

    @Test
    fun `given the keystore fails, when reading credentials, then throw without deleting anything`() {
        givenKeystoreFails()

        assertFailsWith<GeneralSecurityException> { sut.getCredentials(site) }

        verify(preferences, never()).deleteFile()
        verify(preferences, never()).deleteFileAndMasterKey()
    }

    @Test
    fun `given the keystore fails with an unchecked exception, when reading, then throw a security exception`() {
        whenever(preferences.open()).thenThrow(NullPointerException())
        whenever(preferences.checkKeystoreWorks()).thenThrow(ProviderException())

        assertFailsWith<GeneralSecurityException> { sut.getCredentials(site) }

        verify(preferences, never()).deleteFileAndMasterKey()
    }

    @Test
    fun `given the keystore recovers after a failure, when reading again, then return the saved credentials`() {
        givenSavedCredentials()
        whenever(preferences.open()).doAnswer { throw keystoreError }.thenReturn(savedPrefs)
        doAnswer { throw keystoreError }.whenever(preferences).checkKeystoreWorks()
        assertFailsWith<GeneralSecurityException> { sut.getCredentials(site) }

        assertEquals(credentials, sut.getCredentials(site))
    }

    @Test
    fun `given the first attempt fails but the keystore works, when reading, then retry before deleting`() {
        givenSavedCredentials()
        whenever(preferences.open()).doAnswer { throw keystoreError }.thenReturn(savedPrefs)

        assertEquals(credentials, sut.getCredentials(site))

        verify(preferences, never()).deleteFileAndMasterKey()
    }

    @Test
    fun `given the file can't be decrypted, when reading credentials, then recreate the file`() {
        whenever(preferences.open())
            .doAnswer { throw GeneralSecurityException("bad tag") }
            .doAnswer { throw GeneralSecurityException("bad tag") }
            .thenReturn(newPrefs)

        assertNull(sut.getCredentials(site))

        inOrder(preferences) {
            verify(preferences).checkKeystoreWorks()
            verify(preferences).deleteFileAndMasterKey()
        }
    }

    @Test
    fun `given the keystore keeps failing, when reading credentials again, then report it only once`() {
        givenKeystoreFails()

        repeat(2) { assertFailsWith<GeneralSecurityException> { sut.getCredentials(site) } }

        verify(crashLogger).sendReport(eq(keystoreError), any(), any())
    }

    @Test
    fun `given the file can't be decrypted, when reading credentials, then report that it was recreated`() {
        val decryptionError = GeneralSecurityException("bad tag")
        whenever(preferences.open())
            .doAnswer { throw decryptionError }
            .doAnswer { throw decryptionError }
            .thenReturn(newPrefs)

        sut.getCredentials(site)

        verify(crashLogger).sendReport(eq(decryptionError), any(), eq("Recreating the application passwords file"))
    }

    @Test
    fun `given the first attempt fails but the retry works, when reading, then don't report anything`() {
        givenSavedCredentials()
        whenever(preferences.open()).doAnswer { throw keystoreError }.thenReturn(savedPrefs)

        sut.getCredentials(site)

        verifyNoInteractions(crashLogger)
    }

    @Test
    fun `given the keystore fails, when checking for credentials, then return false`() {
        givenKeystoreFails()

        assertFalse(sut.hasCredentials(site))
    }

    @Test
    fun `given the keystore fails, when deleting credentials, then delete the file`() {
        givenKeystoreFails()

        sut.deleteCredentials(site)

        verify(preferences).deleteFile()
    }

    private fun givenKeystoreFails() {
        whenever(preferences.open()).doAnswer { throw keystoreError }
        whenever(preferences.checkKeystoreWorks()).doAnswer { throw keystoreError }
    }

    private fun givenSavedCredentials() {
        savedPrefs.edit()
            .putString("username_test-site.com", credentials.userName)
            .putString("app_password_test-site.com", credentials.password)
            .putString("app_password_uuid_test-site.com", credentials.uuid)
            .commit()
    }

    private fun prefs(name: String): SharedPreferences =
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(name, Context.MODE_PRIVATE)
}
