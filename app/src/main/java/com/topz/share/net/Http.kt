package com.topz.share.net

import java.io.InputStream
import java.net.URLDecoder
import java.util.Locale

data class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    /** Lowercase ang mga key. */
    val headers: Map<String, String>,
)

sealed interface ByteRange {
    data object None : ByteRange
    data object Unsatisfiable : ByteRange
    data class Ok(val start: Long, val end: Long) : ByteRange
}

object HttpParser {
    private const val MAX_LINE = 8192
    private const val MAX_HEADERS = 64

    fun parse(input: InputStream): HttpRequest? {
        val requestLine = readLine(input) ?: return null
        val parts = requestLine.split(' ')
        if (parts.size < 3) return null

        val headers = mutableMapOf<String, String>()
        var count = 0
        while (true) {
            val line = readLine(input) ?: return null
            if (line.isEmpty()) break
            count++
            if (count > MAX_HEADERS) return null
            val i = line.indexOf(':')
            if (i > 0) {
                headers[line.substring(0, i).trim().lowercase(Locale.ROOT)] =
                    line.substring(i + 1).trim()
            }
        }

        val target = parts[1]
        val q = target.indexOf('?')
        val path = if (q < 0) target else target.substring(0, q)
        val query = if (q < 0) emptyMap() else parseQuery(target.substring(q + 1))
        return HttpRequest(parts[0], path, query, headers)
    }

    fun parseQuery(qs: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        for (pair in qs.split('&')) {
            if (pair.isEmpty()) continue
            val i = pair.indexOf('=')
            if (i < 0) {
                out[decode(pair)] = ""
            } else {
                out[decode(pair.substring(0, i))] = decode(pair.substring(i + 1))
            }
        }
        return out
    }

    private fun decode(s: String): String =
        try {
            URLDecoder.decode(s, "UTF-8")
        } catch (e: IllegalArgumentException) {
            s
        }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            if (sb.length > MAX_LINE) return null
        }
        return sb.toString()
    }
}

private val RANGE_REGEX = Regex("""bytes=(\d*)-(\d*)""")

/** Single-range lang ang suportado. Ginagamit ito para sa resume ng naputol na download. */
fun parseRange(header: String?, size: Long): ByteRange {
    if (header == null || size < 0) return ByteRange.None
    val m = RANGE_REGEX.matchEntire(header.trim()) ?: return ByteRange.None
    val s = m.groupValues[1]
    val e = m.groupValues[2]
    if (s.isEmpty() && e.isEmpty()) return ByteRange.None

    if (s.isEmpty()) {
        val n = e.toLongOrNull() ?: return ByteRange.Unsatisfiable
        if (n == 0L || size == 0L) return ByteRange.Unsatisfiable
        return ByteRange.Ok(maxOf(0L, size - n), size - 1)
    }

    val start = s.toLongOrNull() ?: return ByteRange.Unsatisfiable
    val end = if (e.isEmpty()) size - 1 else minOf(e.toLongOrNull() ?: return ByteRange.Unsatisfiable, size - 1)
    if (start >= size || start > end) return ByteRange.Unsatisfiable
    return ByteRange.Ok(start, end)
}
