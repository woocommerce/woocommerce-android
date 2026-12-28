package com.woocommerce.android.cardreader.remote

import com.woocommerce.android.cardreader.remote.CardReaderRemoteCertificateKeyType.ECDSA_256
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CardReaderRemoteStoredCertificateFactoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `given a certificate was created, when created again, then the same key is used`() {
        CardReaderRemoteCertificateKeyType.entries.forEach { keyType ->
            // GIVEN
            val first = aFactory().create(keyType)

            // WHEN
            val second = aFactory().create(keyType)

            // THEN
            assertThat(second.certificate).isEqualTo(first.certificate)
            assertThat(second.keyPair.private.encoded).isEqualTo(first.keyPair.private.encoded)
        }
    }

    @Test
    fun `given the stored certificate is damaged, when created, then a new one replaces it`() {
        // GIVEN
        val damaged = aFactory().create(ECDSA_256)
        folder.root.listFiles().orEmpty().single().writeText("damaged")

        // WHEN
        val replacement = aFactory().create(ECDSA_256)

        // THEN
        assertThat(replacement.certificate).isNotEqualTo(damaged.certificate)
        assertThat(aFactory().create(ECDSA_256).certificate).isEqualTo(replacement.certificate)
    }

    private fun aFactory() = CardReaderRemoteStoredCertificateFactory(
        directory = folder.root,
        newCertificateFactory = CardReaderRemoteTlsServer.NEW_CERTIFICATE_FACTORY,
    )
}
