package com.topz.share

import com.topz.share.share.QrPayload
import com.topz.share.share.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrPayloadTest {
    @Test
    fun roundTrip() {
        val p = QrPayload("192.168.1.5", 44331, "abc-_123", "ff00aa")
        assertEquals(p, QrPayload.decode(p.encode()))
    }

    @Test
    fun rejectsGarbage() {
        assertNull(QrPayload.decode("https://example.com"))
        assertNull(QrPayload.decode("topzshare://connect?h=1.2.3.4"))
        assertNull(QrPayload.decode("topzshare://connect?h=1.2.3.4&p=0&t=a&f=b"))
        assertNull(QrPayload.decode("topzshare://connect?h=1.2.3.4&p=abc&t=a&f=b"))
    }

    @Test
    fun tokensAreUniqueAndUrlSafe() {
        val a = Tokens.newToken()
        val b = Tokens.newToken()
        assertNotEquals(a, b)
        assertTrue(a.matches(Regex("[A-Za-z0-9_-]{22}")))
    }
}
