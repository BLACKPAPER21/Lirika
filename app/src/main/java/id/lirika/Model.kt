package id.lirika

import android.graphics.Bitmap
import id.lirika.lyrics.LrcLine

data class Track(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0,
) {
    /** Kunci cache: tidak peka huruf besar/kecil dan spasi ganda. */
    val key: String get() = "${norm(title)}|${norm(artist)}"

    /** Judul sama tapi durasi beda = rekaman lain, jadi waktu liriknya juga lain. Durasi 0 = belum diketahui. */
    fun isSameRecording(current: Track?): Boolean = current != null && current.key == key &&
        (durationMs <= 0 || kotlin.math.abs(durationMs - current.durationMs) <= 2_000)

    private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")
}

/** Jangkar posisi dari pemutar; posisi sekarang dihitung, bukan di-poll. */
data class Playback(
    val positionMs: Long = 0,
    val updatedAt: Long = 0,
    val speed: Float = 1f,
    val playing: Boolean = false,
) {
    fun at(now: Long, durationMs: Long): Long {
        val elapsed = if (playing) ((now - updatedAt).coerceAtLeast(0) * speed).toLong() else 0L
        val pos = (positionMs + elapsed).coerceAtLeast(0)
        return if (durationMs > 0) pos.coerceAtMost(durationMs) else pos
    }
}

enum class Status { IDLE, LOADING, SYNCED, PLAIN, INSTRUMENTAL, NOT_FOUND, ERROR }

data class AppState(
    val track: Track? = null,
    val playback: Playback = Playback(),
    val art: Bitmap? = null,
    val status: Status = Status.IDLE,
    val lines: List<LrcLine> = emptyList(),
    /** Naik setiap lirik berganti, supaya halaman OBS tahu kapan harus ambil ulang. */
    val lyricsRev: Int = 0,
    val offsetMs: Long = 0,
    /** Layar cari sedang terbuka: overlay minggir dulu supaya tidak menutupi hasilnya. */
    val searching: Boolean = false,
) {
    fun position(now: Long): Long =
        (playback.at(now, track?.durationMs ?: 0) + offsetMs).coerceAtLeast(0)

    val message: String
        get() = when (status) {
            Status.IDLE -> "Putar lagu di Spotify atau YouTube Music"
            Status.LOADING -> "Mencari lirik…"
            Status.INSTRUMENTAL -> "♪ Instrumental ♪"
            Status.NOT_FOUND -> "Lirik belum ada. Coba cari manual."
            Status.ERROR -> "Gagal mengambil lirik. Cek internet, lalu sinkron ulang."
            Status.SYNCED, Status.PLAIN -> ""
        }
}
