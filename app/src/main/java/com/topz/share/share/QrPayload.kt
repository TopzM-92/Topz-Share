package com.topz.share.share

import java.security.SecureRandom
import java.util.Base64

/**
 * Laman ng QR: saan kokonekta ang receiver, anong token ang gagamitin, at anong
 * certificate fingerprint ang dapat tumugma (para walang makapagpanggap).
 */
data class QrPayload(
    val host: String,
    val port: Int,
    val token: String,
    val fingerprint: String,
) {
    fun encode(): String = "$PREFIX?h=$host&p=$port&t=$token&f=$fingerprint"

    companion object {
        const val PREFIX = "topzshare://connect"

        fun decode(text: String): QrPayload? {
            if (!text.startsWith("$PREFIX?")) return null
            val params = HashMap<String, String>()
            for (part in text.substring(PREFIX.length + 1).split('&')) {
                val i = part.indexOf('=')
                if (i > 0) params[part.substring(0, i)] = part.substring(i + 1)
            }
            val host = params["h"] ?: return null
            val port = params["p"]?.toIntOrNull() ?: return null
            val token = params["t"] ?: return null
            val fingerprint = params["f"] ?: return null
            if (host.isEmpty() || token.isEmpty() || fingerprint.isEmpty()) return null
            if (port !in 1..65535) return null
            return QrPayload(host, port, token, fingerprint)
        }
    }
}

object Tokens {
    /** 128-bit random token, URL-safe (walang kailangang i-escape sa QR). */
    fun newToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
