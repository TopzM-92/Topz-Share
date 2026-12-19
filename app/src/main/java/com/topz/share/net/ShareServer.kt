package com.topz.share.net

import android.content.Context
import android.net.Uri
import com.topz.share.model.SharedItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket

/**
 * Maliit na HTTPS server (TLS 1.2/1.3) para sa pagbabahagi ng mga napiling file.
 *
 *   GET /api/items?t=TOKEN        -> JSON listahan ng files
 *   GET /api/items/{id}?t=TOKEN   -> laman ng file (may suporta sa Range para sa resume)
 *
 * Kailangan ng tamang token ang bawat request.
 */
class ShareServer(
    private val context: Context,
    private val items: List<SharedItem>,
    private val token: String,
    private val sslContext: SSLContext,
    private val onProgress: (itemId: Int, sent: Long) -> Unit,
    private val onDone: (itemId: Int) -> Unit,
) {
    private var serverSocket: SSLServerSocket? = null
    private val pool: ExecutorService = Executors.newCachedThreadPool()

    @Volatile
    private var running = false

    /** Bumabalik ang port na ginamit. */
    fun start(): Int {
        val ss = sslContext.serverSocketFactory.createServerSocket(0, 50) as SSLServerSocket
        val protocols = ss.supportedProtocols.filter { it == "TLSv1.2" || it == "TLSv1.3" }
        if (protocols.isNotEmpty()) ss.enabledProtocols = protocols.toTypedArray()
        serverSocket = ss
        running = true
        pool.execute { acceptLoop(ss) }
        return ss.localPort
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (e: IOException) {
            // ayos lang
        }
        pool.shutdownNow()
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running) {
            try {
                val socket = ss.accept()
                pool.execute { handleSafely(socket) }
            } catch (e: RejectedExecutionException) {
                break
            } catch (e: IOException) {
                if (!running) break
                try {
                    Thread.sleep(50)
                } catch (ie: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun handleSafely(socket: Socket) {
        try {
            handle(socket)
        } catch (e: IOException) {
            // naputol ang koneksyon o pumalya ang TLS handshake
        } catch (e: RuntimeException) {
            // huwag hayaang bumagsak ang server dahil sa isang request
        } finally {
            try {
                socket.close()
            } catch (e: IOException) {
                // ayos lang
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.soTimeout = 30_000
        val input = BufferedInputStream(socket.getInputStream())
        val out = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)

        val req = HttpParser.parse(input) ?: return
        if (req.method != "GET") {
            respondText(out, "405 Method Not Allowed", "Method Not Allowed")
            return
        }
        val given = req.query["t"] ?: ""
        if (!MessageDigest.isEqual(given.toByteArray(Charsets.UTF_8), token.toByteArray(Charsets.UTF_8))) {
            respondText(out, "403 Forbidden", "Forbidden")
            return
        }

        if (req.path == "/api/items") {
            respondItems(out)
            return
        }
        if (req.path.startsWith("/api/items/")) {
            val id = req.path.removePrefix("/api/items/").toIntOrNull()
            val item = if (id == null) null else items.firstOrNull { it.id == id }
            if (item == null) {
                respondText(out, "404 Not Found", "Not Found")
            } else {
                sendFile(out, item, req.headers["range"])
            }
            return
        }
        respondText(out, "404 Not Found", "Not Found")
    }

    private fun respondItems(out: OutputStream) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("size", item.size)
                    .put("mime", item.mime),
            )
        }
        val body = JSONObject().put("items", arr).toString()
        respondText(out, "200 OK", body, "application/json; charset=utf-8")
    }

    private fun sendFile(out: OutputStream, item: SharedItem, rangeHeader: String?) {
        val range = parseRange(rangeHeader, item.size)
        if (range is ByteRange.Unsatisfiable) {
            writeHead(out, "416 Range Not Satisfiable", mapOf("Content-Range" to "bytes */${item.size}", "Content-Length" to "0"))
            out.flush()
            return
        }

        val start = if (range is ByteRange.Ok) range.start else 0L
        val end = if (range is ByteRange.Ok) range.end else item.size - 1
        val length = if (item.size >= 0) end - start + 1 else -1L

        val ins = context.contentResolver.openInputStream(Uri.parse(item.uri))
        if (ins == null) {
            respondText(out, "404 Not Found", "File unavailable")
            return
        }

        val headers = linkedMapOf(
            "Content-Type" to item.mime.filter { it != '\r' && it != '\n' },
            "Accept-Ranges" to "bytes",
            "Content-Disposition" to "attachment; filename*=UTF-8''" +
                URLEncoder.encode(item.name, "UTF-8").replace("+", "%20"),
        )
        if (length >= 0) headers["Content-Length"] = length.toString()
        val status = if (range is ByteRange.Ok) {
            headers["Content-Range"] = "bytes $start-$end/${item.size}"
            "206 Partial Content"
        } else {
            "200 OK"
        }
        writeHead(out, status, headers)

        ins.use { stream ->
            skipFully(stream, start)
            val buf = ByteArray(64 * 1024)
            var remaining = length
            var sent = 0L
            var lastEmit = 0L
            while (remaining != 0L) {
                val want = if (remaining < 0) buf.size else minOf(buf.size.toLong(), remaining).toInt()
                val n = stream.read(buf, 0, want)
                if (n < 0) break
                out.write(buf, 0, n)
                sent += n
                if (remaining > 0) remaining -= n
                val now = System.nanoTime()
                if (now - lastEmit > 250_000_000L) {
                    lastEmit = now
                    onProgress(item.id, start + sent)
                }
            }
            out.flush()
            onProgress(item.id, start + sent)
            val complete = if (item.size >= 0) start + sent >= item.size else true
            if (complete) onDone(item.id)
        }
    }

    private fun skipFully(stream: InputStream, count: Long) {
        var left = count
        while (left > 0) {
            val skipped = stream.skip(left)
            if (skipped <= 0) {
                if (stream.read() < 0) break
                left--
            } else {
                left -= skipped
            }
        }
    }

    private fun respondText(
        out: OutputStream,
        status: String,
        body: String,
        contentType: String = "text/plain; charset=utf-8",
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        writeHead(out, status, mapOf("Content-Type" to contentType, "Content-Length" to bytes.size.toString()))
        out.write(bytes)
        out.flush()
    }

    private fun writeHead(out: OutputStream, status: String, headers: Map<String, String>) {
        val sb = StringBuilder("HTTP/1.1 ").append(status).append("\r\n")
        for ((k, v) in headers) sb.append(k).append(": ").append(v).append("\r\n")
        sb.append("Connection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    }
}
