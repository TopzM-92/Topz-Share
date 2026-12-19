package com.topz.share.net

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.security.auth.x500.X500Principal

/**
 * Self-signed certificate na ginawa ng AndroidKeyStore (walang dagdag na library).
 * Ang private key ay hindi lumalabas sa keystore. Ang fingerprint ng cert ay
 * ilalagay sa QR para ma-pin ng receiver.
 */
object TlsIdentity {
    private const val ALIAS = "topz_share_tls"
    private const val PROVIDER = "AndroidKeyStore"

    class Identity(val sslContext: SSLContext, val fingerprintHex: String)

    fun load(): Identity {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        if (!ks.containsAlias(ALIAS)) generate()

        val cert = ks.getCertificate(ALIAS) as X509Certificate
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, null)

        val ctx = SSLContext.getInstance("TLS")
        ctx.init(kmf.keyManagers, null, null)
        return Identity(ctx, Hashing.sha256Hex(cert.encoded))
    }

    private fun generate() {
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_DECRYPT,
        )
            .setKeySize(2048)
            .setCertificateSubject(X500Principal("CN=Topz Share"))
            .setDigests(
                KeyProperties.DIGEST_NONE,
                KeyProperties.DIGEST_SHA1,
                KeyProperties.DIGEST_SHA256,
                KeyProperties.DIGEST_SHA384,
                KeyProperties.DIGEST_SHA512,
            )
            .setSignaturePaddings(
                KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,
                KeyProperties.SIGNATURE_PADDING_RSA_PSS,
            )
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
            .build()
        val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, PROVIDER)
        kpg.initialize(spec)
        kpg.generateKeyPair()
    }
}
