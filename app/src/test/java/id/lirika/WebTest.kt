package id.lirika

import id.lirika.lyrics.LrcLine
import id.lirika.web.HttpServer
import id.lirika.web.Request
import id.lirika.web.WebOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.Socket

class WebTest {
    private fun route(path: String, k: String? = "rahasia", host: String = "192.168.1.5:8787", method: String = "GET") =
        WebOverlay.route(
            Request(method, path, if (k == null) emptyMap() else mapOf("k" to k), host), "rahasia",
            asset = { it.toByteArray() }, json = { "{}".toByteArray() })

    @Test fun `rute dan penolakan`() {
        assertEquals(200, route("/").code)
        assertEquals(200, route("/state").code)
        assertEquals(200, route("/overlay.js", k = null).code)
        assertEquals("fonts/lora_italic.ttf", route("/lora_italic.ttf", k = null).body.decodeToString())
        assertEquals(403, route("/", k = null).code)
        assertEquals(403, route("/state", k = "salah").code)
        assertEquals(403, route("/", host = "jahat.example:8787").code)
        assertEquals(403, route("/", host = "").code)
        assertEquals(405, route("/", method = "POST").code)
        assertEquals(404, route("/../databases/x").code)
    }

    @Test fun `token kosong tidak pernah cocok`() {
        val r = WebOverlay.route(Request("GET", "/state", emptyMap(), "127.0.0.1"), "", { ByteArray(0) }, { ByteArray(0) })
        assertEquals(403, r.code)
    }

    @Test fun `hanya alamat lokal`() {
        fun ip(s: String) = HttpServer.isLocal(InetAddress.getByName(s))
        assertTrue(ip("192.168.43.2") && ip("10.0.0.2") && ip("127.0.0.1"))
        assertFalse(ip("8.8.8.8"))
    }

    @Test fun `state JSON mengirim lirik hanya saat revisi beda`() {
        val jahat = "<script>alert(1)</script>"
        val st = AppState(Track(jahat, "A", durationMs = 100_000), Playback(5_000, 1_000, 1f, true),
            status = Status.SYNCED, lines = listOf(LrcLine(1, "x")), lyricsRev = 4, offsetMs = 250)
        val o = WebOverlay.stateJson(st, Settings(), 2_000, null)
        assertEquals(6_250, o.getLong("pos"))
        assertEquals(jahat, o.getString("title"))
        assertEquals("#ff8fb8", WebOverlay.stateJson(st, Settings().pickRest(0xFFFF8FB8.toInt()), 0, null).getJSONObject("cfg").getString("rest"))
        assertEquals("x", o.getJSONArray("lines").getJSONArray(0).getString(1))
        assertFalse(WebOverlay.stateJson(st, Settings(), 2_000, o.getString("rev")).has("lines"))
        assertTrue(WebOverlay.stateJson(st, Settings(), 2_000, "4").has("lines")) // revisi dari sesi lama
    }

    @Test fun `urutan gaya di overlay js sama dengan aplikasi`() {
        val js = java.io.File("src/main/assets/overlay.js").readText()
        val list = js.substringAfter("const STYLES = [").substringBefore("]")
        assertEquals(Style.entries.drop(1).map { it.name }, Regex("'(\\w+)'").findAll(list).map { it.groupValues[1] }.toList())
    }

    @Test fun `server sungguhan lewat soket`() {
        HttpServer(0) { r -> WebOverlay.route(r, "k1", { "aset".toByteArray() }, { "{\"rev\":\"$it\"}".toByteArray() }) }.use { srv ->
            fun ask(raw: String) = Socket("127.0.0.1", srv.port).use { s ->
                s.getOutputStream().write(raw.toByteArray())
                s.shutdownOutput()
                s.getInputStream().readBytes().decodeToString()
            }
            val ok = ask("GET /state?k=k1&rev=7 HTTP/1.1\r\nHost: 127.0.0.1:8787\r\n\r\n")
            assertTrue(ok, ok.startsWith("HTTP/1.1 200 OK") && ok.endsWith("{\"rev\":\"7\"}"))
            assertTrue("Content-Security-Policy" in ok)
            assertTrue(ask("sampah\r\n\r\n").startsWith("HTTP/1.1 400"))
            // Header raksasa diputus tanpa jawaban; server harus tetap hidup setelahnya.
            val big = runCatching { ask("GET / HTTP/1.1\r\nX: ${"a".repeat(20_000)}\r\n\r\n") }.getOrDefault("")
            assertEquals("", big)
            repeat(50) { assertTrue(ask("GET /?k=k1 HTTP/1.1\r\nHost: localhost\r\n\r\n").endsWith("aset")) }
        }
    }
}
