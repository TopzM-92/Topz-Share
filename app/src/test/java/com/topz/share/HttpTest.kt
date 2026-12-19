package com.topz.share

import com.topz.share.net.ByteRange
import com.topz.share.net.Hashing
import com.topz.share.net.HttpParser
import com.topz.share.net.parseRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class HttpTest {
    @Test
    fun parsesRequest() {
        val raw = "GET /api/items/2?t=abc%2D1&x HTTP/1.1\r\nHost: x\r\nRange: bytes=10-\r\n\r\n"
        val req = HttpParser.parse(ByteArrayInputStream(raw.toByteArray()))
        assertNotNull(req)
        req!!
        assertEquals("GET", req.method)
        assertEquals("/api/items/2", req.path)
        assertEquals("abc-1", req.query["t"])
        assertEquals("", req.query["x"])
        assertEquals("bytes=10-", req.headers["range"])
    }

    @Test
    fun rejectsBadRequestLine() {
        assertNull(HttpParser.parse(ByteArrayInputStream("garbage\r\n\r\n".toByteArray())))
        assertNull(HttpParser.parse(ByteArrayInputStream(ByteArray(0))))
    }

    @Test
    fun rangeParsing() {
        assertEquals(ByteRange.None, parseRange(null, 100))
        assertEquals(ByteRange.Ok(10, 99), parseRange("bytes=10-", 100))
        assertEquals(ByteRange.Ok(0, 9), parseRange("bytes=0-9", 100))
        assertEquals(ByteRange.Ok(0, 99), parseRange("bytes=0-999", 100))
        assertEquals(ByteRange.Ok(80, 99), parseRange("bytes=-20", 100))
        assertEquals(ByteRange.Unsatisfiable, parseRange("bytes=200-", 100))
        assertEquals(ByteRange.None, parseRange("garbage", 100))
        assertEquals(ByteRange.None, parseRange("bytes=0-9", -1))
    }

    @Test
    fun sha256OfEmptyInput() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Hashing.sha256Hex(ByteArray(0)),
        )
    }
}
