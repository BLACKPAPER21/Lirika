package id.lirika.lyrics

import id.lirika.Track
import id.lirika.artistAndTitle
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.math.abs

data class Lyrics(val synced: String, val plain: String, val instrumental: Boolean = false) {
    val usable: Boolean get() = synced.isNotBlank() || plain.isNotBlank() || instrumental
}

data class Hit(val title: String, val artist: String, val album: String, val durationSec: Double, val lyrics: Lyrics)

/**
 * Cache disk -> LRCLIB /api/get -> LRCLIB /api/search.
 * [http] mengembalikan isi respons, null untuk 404, dan melempar IOException untuk gangguan lain.
 */
class LyricsRepo(private val dir: File, private val http: (String) -> String? = ::httpGet) {

    /** null = memang tidak ada. IOException = jaringan bermasalah, boleh dicoba lagi. */
    fun load(track: Track): Lyrics? {
        readCache(track)?.let { return it }
        val found = fetch(track) ?: return null
        writeCache(track, found)
        return found
    }

    private fun fetch(track: Track): Lyrics? {
        if (track.title.isBlank() || track.artist.isBlank()) return null
        val exact = getExact(track)
        if (exact != null && (exact.synced.isNotBlank() || exact.instrumental)) return exact
        return find(track.title, track.artist, track.durationMs)
            // Aplikasi ala YouTube: judulnya "Artis - Judul", artisnya nama kanal.
            ?: cleanTitle(track.title).artistAndTitle()?.let { (a, t) -> find(t, a, track.durationMs) }
            ?: exact
    }

    private fun find(title: String, artist: String, durationMs: Long): Lyrics? {
        val path = "search?track_name=${enc(cleanTitle(title))}&artist_name=${enc(firstArtist(artist))}"
        return best(request(path)?.let(::parseHits).orEmpty(), durationMs)
    }

    private fun getExact(track: Track): Lyrics? {
        if (track.durationMs <= 0) return null
        val body = request(
            "get?track_name=${enc(track.title)}&artist_name=${enc(track.artist)}" +
                "&album_name=${enc(track.album)}&duration=${(track.durationMs + 500) / 1000}"
        ) ?: return null
        return parseHit(json { JSONObject(body) }).lyrics.takeIf { it.usable }
    }

    fun search(query: String): List<Hit> =
        if (query.isBlank()) emptyList() else request("search?q=${enc(query.trim())}")?.let(::parseHits).orEmpty()

    private fun request(path: String) = http("$BASE/$path")

    private fun parseHits(body: String): List<Hit> {
        val arr = json { JSONArray(body) }
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map(::parseHit).filter { it.lyrics.usable }
    }

    private fun parseHit(o: JSONObject) = Hit(
        str(o, "trackName"), str(o, "artistName"), str(o, "albumName"), o.optDouble("duration", 0.0),
        Lyrics(str(o, "syncedLyrics"), str(o, "plainLyrics"), o.optBoolean("instrumental")),
    )

    fun readCache(track: Track): Lyrics? {
        val f = file(track)
        if (!f.exists()) return null
        return try {
            val o = JSONObject(f.readText())
            f.setLastModified(System.currentTimeMillis()) // penanda "terakhir dipakai" untuk trim()
            Lyrics(str(o, "synced"), str(o, "plain"), o.optBoolean("instrumental")).takeIf { it.usable }
        } catch (e: JSONException) {
            f.delete() // rusak: buang, nanti diambil ulang
            null
        } catch (e: IOException) {
            null
        }
    }

    fun writeCache(track: Track, l: Lyrics) {
        val body = JSONObject().put("synced", l.synced).put("plain", l.plain).put("instrumental", l.instrumental)
        try {
            dir.mkdirs()
            val tmp = File.createTempFile("lrc", ".tmp", dir)
            tmp.writeText(body.toString())
            val target = file(track)
            if (!tmp.renameTo(target)) tmp.copyTo(target, overwrite = true).also { tmp.delete() }
            trim()
        } catch (e: IOException) {
            // Penyimpanan penuh: lirik tetap tampil, cuma tidak tersimpan.
        }
    }

    private fun trim() {
        val files = dir.listFiles().orEmpty()
        files.sortedBy { it.lastModified() }.take((files.size - MAX_CACHE).coerceAtLeast(0)).forEach { it.delete() }
    }

    private fun file(track: Track): File {
        val id = "${track.key}|${(track.durationMs + 500) / 1000}"
        val hash = MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
        return File(dir, hash.joinToString("") { "%02x".format(it) } + ".json")
    }

    companion object {
        const val BASE = "https://lrclib.net/api"
        private const val MAX_CACHE = 1000
        private const val MAX_BODY = 4 * 1024 * 1024
        private val I = RegexOption.IGNORE_CASE
        private val TITLE_NOISE = listOf(
            Regex("""\s*[(\[][^)\]]*\b(feat|ft|with|official|lyrics?|audio|video|remaster(ed)?|mv)\b[^)\]]*[)\]]""", I),
            Regex("""\s+-\s+.*\b(remaster(ed)?|version|edit|mono|stereo)\b.*$""", I),
            Regex("""\s+(feat|ft)\.?\s.*$""", I),
        )
        private val ARTIST_SEP = Regex(""",|;|\s+&\s+|\s+(?:feat|ft)\.?\s+|\s+•\s+""", I)

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        // optString Android mengubah JSON null jadi teks "null"
        private fun str(o: JSONObject, k: String) = if (o.isNull(k)) "" else o.optString(k, "")

        private fun <T> json(block: () -> T): T = try { block() } catch (e: JSONException) {
            throw IOException("Respons LRCLIB tidak terbaca", e)
        }

        /** Durasi beda lebih dari 5 detik berarti rekaman lain: teksnya boleh dipakai, waktunya tidak. */
        fun best(hits: List<Hit>, durationMs: Long): Lyrics? {
            fun diff(h: Hit) = if (durationMs <= 0 || h.durationSec <= 0) 0.0 else abs(h.durationSec - durationMs / 1000.0)
            hits.filter { it.lyrics.synced.isNotBlank() && diff(it) <= 5 }.minByOrNull(::diff)?.let { return it.lyrics }
            val near = hits.filter { diff(it) <= 15 }.minByOrNull(::diff)?.lyrics ?: return null
            val text = near.plain.ifBlank { Lrc.parse(near.synced).joinToString("\n") { it.text } }
            return near.copy(synced = "", plain = text)
        }

        fun cleanTitle(t: String): String =
            TITLE_NOISE.fold(t) { acc, noise -> acc.replace(noise, "") }.trim().ifEmpty { t }

        fun firstArtist(a: String): String =
            a.removeSuffix(" - Topic").split(ARTIST_SEP).first().trim().ifEmpty { a }

        private fun httpGet(url: String): String? {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 20_000
                c.setRequestProperty("User-Agent", "Lirika/1.0 (Android)")
                c.setRequestProperty("Accept", "application/json")
                val code = c.responseCode
                if (code == 404) return null
                if (code != 200) throw IOException("LRCLIB membalas HTTP $code")
                return c.inputStream.use(::readLimited)
            } finally {
                c.disconnect()
            }
        }

        private fun readLimited(input: InputStream): String {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) return out.toString("UTF-8")
                out.write(buf, 0, n)
                if (out.size() > MAX_BODY) throw IOException("Respons terlalu besar")
            }
        }
    }
}
