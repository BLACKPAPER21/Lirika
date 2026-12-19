package id.lirika.web

import android.content.Context
import android.os.SystemClock
import android.util.Log
import id.lirika.AppState
import id.lirika.Backdrop
import id.lirika.Settings
import id.lirika.Store
import id.lirika.contrastOn
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.MessageDigest

/** Halaman Browser Source untuk OBS / TikTok LIVE Studio. Hanya baca, tidak bisa mengubah apa pun. */
class WebOverlay(private val ctx: Context) {
    private var server: HttpServer? = null

    fun setRunning(on: Boolean) {
        if (on == (server != null)) return
        if (!on) {
            server?.close()
            server = null
            return
        }
        try {
            server = HttpServer(PORT) { route(it, Store.settings.webToken, ::asset, ::json) }
            error = null
        } catch (e: IOException) {
            Log.w("Lirika", "Port $PORT gagal dibuka", e)
            error = "Port $PORT sedang dipakai aplikasi lain."
        }
    }

    private fun asset(name: String) = ctx.assets.open(name).use { it.readBytes() }

    private fun json(knownRev: String?) =
        stateJson(Store.state, Store.settings, SystemClock.elapsedRealtime(), knownRev).toString().toByteArray()

    companion object {
        const val PORT = 8787

        /** Revisi mulai dari nol lagi tiap aplikasi hidup; ini membedakannya di mata halaman OBS. */
        private val BOOT = System.currentTimeMillis()

        /** Pesan untuk layar utama kalau server gagal jalan. */
        @Volatile var error: String? = null
            private set

        fun route(r: Request, token: String, asset: (String) -> ByteArray, json: (String?) -> ByteArray): Response = when {
            !HttpServer.hostIsSafe(r.host) -> Response(403, body = "Buka lewat alamat IP HP.".toByteArray())
            r.method != "GET" -> Response(405)
            r.path == "/overlay.js" -> Response(200, "text/javascript; charset=utf-8", asset("overlay.js"))
            r.path == "/overlay.css" -> Response(200, "text/css; charset=utf-8", asset("overlay.css"))
            r.path == "/source_sans_3.ttf" || r.path == "/lora_italic.ttf" -> Response(200, "font/ttf", asset("fonts" + r.path))
            r.path != "/" && r.path != "/state" -> Response(404)
            !sameToken(r.query["k"].orEmpty(), token) ->
                Response(403, body = "Kode di alamat salah. Salin ulang alamatnya dari Lirika.".toByteArray())
            r.path == "/" -> Response(200, "text/html; charset=utf-8", asset("overlay.html"))
            else -> Response(200, "application/json; charset=utf-8", json(r.query["rev"]))
        }

        private fun sameToken(a: String, b: String) =
            b.isNotEmpty() && MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

        /** Lirik hanya dikirim kalau revisi di halaman sudah ketinggalan. */
        fun stateJson(st: AppState, s: Settings, now: Long, knownRev: String?): JSONObject {
            val rev = "$BOOT-${st.lyricsRev}"
            val o = JSONObject()
                .put("rev", rev)
                .put("status", st.status.name)
                .put("message", st.message)
                .put("title", st.track?.title.orEmpty())
                .put("artist", st.track?.artist.orEmpty())
                .put("seed", st.track?.key.hashCode())
                .put("dur", st.track?.durationMs ?: 0L)
                .put("pos", st.position(now))
                .put("playing", st.playback.playing)
                .put("speed", st.playback.speed.toDouble())
                .put("cfg", JSONObject()
                    .put("style", s.style.name)
                    .put("particles", s.particles.name)
                    .put("align", s.align.name.lowercase())
                    .put("text", css(s.textColor))
                    .put("rest", css(s.restColor))
                    .put("accent", css(s.accentColor))
                    .put("bg", css(s.bgColor))
                    .put("font", s.fontSp)
                    .put("onAccent", css(contrastOn(s.accentColor)))
                    .put("bare", s.backdrop == Backdrop.LYRICS)
                    .put("card", s.cardVisible)
                    .put("brand", s.showBrand))
            if (knownRev != rev) {
                o.put("lines", JSONArray(st.lines.map { JSONArray(listOf(it.timeMs, it.text)) }))
            }
            return o
        }

        private fun css(c: Int) = "#%06x".format(c and 0xFFFFFF)

        /** Alamat HP di Wi-Fi/hotspot/tethering USB; null kalau tidak tersambung ke jaringan lokal. */
        fun localIp(): String? = try {
            NetworkInterface.getNetworkInterfaces().asSequence()
                .filter { it.isUp && !it.isLoopback }
                .sortedBy { n -> LAN_PREFIX.indexOfFirst { n.name.startsWith(it) }.let { if (it < 0) 99 else it } }
                .flatMap { it.inetAddresses.asSequence() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        } catch (e: IOException) {
            null
        }

        private val LAN_PREFIX = listOf("wlan", "swlan", "ap", "softap", "rndis", "usb", "eth")

        fun url(): String? = localIp()?.let { "http://$it:$PORT/?k=${Store.settings.webToken}" }
    }
}
