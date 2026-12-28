package com.woocommerce.android.cardreader.remote

import com.woocommerce.android.cardreader.remote.CardReaderRemoteTlsServer.HeldCertificateFactory
import okhttp3.tls.HeldCertificate
import java.io.File

internal class CardReaderRemoteStoredCertificateFactory(
    private val directory: File,
    private val newCertificateFactory: HeldCertificateFactory,
) : HeldCertificateFactory {
    override fun create(keyType: CardReaderRemoteCertificateKeyType): HeldCertificate {
        val file = File(directory, "card_reader_mode_${keyType.name.lowercase()}.pem")
        return readCertificateOrNull(file) ?: newCertificateFactory.create(keyType).also {
            file.writeText(it.certificatePem() + it.privateKeyPkcs8Pem())
        }
    }

    private fun readCertificateOrNull(file: File): HeldCertificate? {
        if (!file.exists()) return null
        return try {
            HeldCertificate.decode(file.readText())
        } catch (ignored: IllegalArgumentException) {
            null
        }
    }
}
