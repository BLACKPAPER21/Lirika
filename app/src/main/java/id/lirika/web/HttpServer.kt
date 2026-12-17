package id.lirika.web

import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

data class Request(val method: String, val path: String, val query: Map<String, String>, val host: String)

data class Response(val code: Int, val type: String = "text/plain; charset=utf-8", val body: ByteArray = ByteArray(0))

/**
 * Server HTTP mini: GET saja, satu permintaan per koneksi, jumlah thread/ukuran/waktu dibatasi.
 * Konstruktor melempar IOException kalau port sedang dipakai.
 */
class HttpServer(port: Int, private val handle: (Request) -> Response) : AutoCloseable {
    private val server = ServerSocket(port, 16, InetAddress.getByName("0.0.0.0"))
    private val pool = ThreadPoolExecutor(4, 4, 5, TimeUnit.SECONDS, ArrayBlockingQueue(16)).apply { allowCoreThreadTimeOut(true) }
    val port: Int get() = server.localPort

    init {
        Thread({ acceptLoop() }, "lirika-http").apply { isDaemon = true }.start()
    }

    private fun acceptLoop() {
        while (!server.isClosed) {
            val s = try { server.accept() } catch (e: SocketException) { return } catch (e: IOException) { continue }
            try { pool.execute { serve(s) } } catch (e: RejectedExecutionException) { s.close() }
        }
    }

    private fun serve(s: Socket) = s.use {
        try {
            if (!isLocal(s.inetAddress)) return
            s.soTimeout = READ_TIMEOUT_MS
            val res = try {
                parse(readHead(s.getInputStream()))?.let(handle) ?: Response(400)
            } catch (e: RuntimeException) {
                Response(500)
            }
            s.getOutputStream().write(head(res).toByteArray() + res.body)
        } catch (e: IOException) {
            // Klien putus di tengah jalan: wajar.
        }
    }

    private fun readHead(input: InputStream): String {
        val deadline = System.nanoTime() + READ_TIMEOUT_MS * 1_000_000L
        val sb = StringBuilder()
        while (!sb.endsWith("\r\n\r\n")) {
            if (sb.length >= MAX_HEAD || System.nanoTime() > deadline) throw IOException("Header kelewatan batas")
            val b = input.read()
            if (b < 0) throw IOException("Putus")
            sb.append(b.toChar())
        }
        return sb.toString()
    }

    override fun close() {
        server.close()
        pool.shutdownNow()
    }

    companion object {
        private const val MAX_HEAD = 8192
        private const val READ_TIMEOUT_MS = 3000
        private val REASON = mapOf(200 to "OK", 400 to "Bad Request", 403 to "Forbidden", 404 to "Not Found", 405 to "Method Not Allowed")
        private val SAFE_HOST = Regex("""(localhost|\d{1,3}(\.\d{1,3}){3})(:\d{1,5})?""")

        private fun head(r: Response) = buildString {
            append("HTTP/1.1 ${r.code} ${REASON[r.code] ?: "Error"}\r\n")
            append("Content-Type: ${r.type}\r\nContent-Length: ${r.body.size}\r\nConnection: close\r\n")
            append("Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n")
            append("Content-Security-Policy: default-src 'none'; script-src 'self'; connect-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self'\r\n\r\n")
        }

        fun parse(head: String): Request? {
            val lines = head.split("\r\n")
            val parts = lines[0].split(" ")
            if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) return null
            val query = parts[1].substringAfter('?', "").split('&').filter { '=' in it }
                .associate { it.substringBefore('=') to it.substringAfter('=') }
            val host = lines.drop(1).firstOrNull { it.startsWith("Host:", ignoreCase = true) }?.substring(5)?.trim().orEmpty()
            return Request(parts[0], parts[1].substringBefore('?'), query, host)
        }

        /** DNS rebinding selalu datang dengan nama domain; overlay ini hanya dibuka lewat alamat IP. */
        fun hostIsSafe(host: String) = SAFE_HOST.matches(host)

        fun isLocal(a: InetAddress) = a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress
    }
}
