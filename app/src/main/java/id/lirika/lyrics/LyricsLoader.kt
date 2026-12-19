package id.lirika.lyrics

import android.content.Context
import android.util.Log
import id.lirika.Status
import id.lirika.Store
import id.lirika.Track
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/** Jembatan antara lagu aktif dan [LyricsRepo]: urusan thread, coba ulang, dan hasil basi. */
object LyricsLoader {
    private val io = Executors.newCachedThreadPool()
    private val retryDelays = listOf(0L, 2_000L, 6_000L)
    private lateinit var repo: LyricsRepo

    fun init(ctx: Context) { repo = LyricsRepo(File(ctx.filesDir, "lyrics")) }

    /** Dipanggil dari main thread tiap pemutar melaporkan lagu. */
    fun onTrack(track: Track) {
        if (track.isSameRecording(Store.state.track)) {
            if (track.durationMs > 0) Store.update { it.copy(track = track) }
            return
        }
        Store.update {
            it.copy(
                track = track, status = Status.LOADING, lines = emptyList(), estimated = false,
                lyricsRev = it.lyricsRev + 1, offsetMs = Store.offsetFor(track),
            )
        }
        fetch(track)
    }

    fun retry() {
        val s = Store.state
        val track = s.track ?: return
        if (s.status != Status.ERROR && s.status != Status.NOT_FOUND) return
        Store.update { it.copy(status = Status.LOADING) }
        fetch(track)
    }

    /** Pilihan manual pengguna menimpa cache lagu itu; geseran untuk lirik lama tidak berlaku lagi. */
    fun choose(track: Track, lyrics: Lyrics) {
        Store.setOffset(0, track)
        io.execute {
            repo.writeCache(track, lyrics)
            publish(track, lyrics)
        }
    }

    private fun isCurrent(track: Track) = Store.state.track?.isSameRecording(track) == true

    /** [done] dipanggil dari thread latar. */
    fun search(query: String, done: (Result<List<Hit>>) -> Unit) = io.execute {
        done(try { Result.success(repo.search(query)) } catch (e: IOException) { Result.failure(e) })
    }

    private fun fetch(track: Track) = io.execute {
        for (delay in retryDelays) {
            Thread.sleep(delay)
            if (!isCurrent(track)) return@execute // sudah ganti lagu
            try {
                publish(track, repo.load(track))
                return@execute
            } catch (e: IOException) {
                Log.w("Lirika", "Ambil lirik gagal: ${e.message}")
            }
        }
        Store.update { if (isCurrent(track)) it.copy(status = Status.ERROR) else it }
    }

    private fun publish(track: Track, l: Lyrics?) {
        val synced = Lrc.parse(l?.synced.orEmpty())
        val plain = if (synced.isEmpty()) Lrc.plain(l?.plain.orEmpty()) else emptyList()
        val guessed = Lrc.estimate(plain, track.durationMs)
        val lines = synced.ifEmpty { guessed.ifEmpty { plain } }
        val status = when {
            synced.isNotEmpty() || guessed.isNotEmpty() -> Status.SYNCED
            lines.isNotEmpty() -> Status.PLAIN
            l?.instrumental == true -> Status.INSTRUMENTAL
            else -> Status.NOT_FOUND
        }
        Store.update {
            if (!isCurrent(track)) it
            else it.copy(status = status, lines = lines, estimated = guessed.isNotEmpty(), lyricsRev = it.lyricsRev + 1)
        }
    }
}
