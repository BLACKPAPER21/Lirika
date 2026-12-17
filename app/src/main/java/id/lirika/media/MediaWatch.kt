package id.lirika.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import id.lirika.Playback
import id.lirika.Store
import id.lirika.Track
import id.lirika.lyrics.LyricsLoader

/**
 * Pengamat lagu yang sedang diputar. Yang diperiksa sistem cuma izin [MediaListener], bukan apakah
 * service-nya hidup, jadi ini jalan langsung dari layar aplikasi atau service overlay.
 * Dipanggil hanya dari main thread.
 */
object MediaWatch {
    private val PLAYERS = setOf("com.spotify.music", "com.google.android.apps.youtube.music")
    private val main = Handler(Looper.getMainLooper())
    private val publishTrack = Runnable { pushTrack() }
    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { watch(it.orEmpty()) }
    private var owners: Set<Any> = emptySet()
    private var watched: List<Pair<MediaController, MediaController.Callback>> = emptyList()

    /** Mulai mengamati, atau baca ulang kalau sudah jalan. Pasangkan dengan [stop] dari [owner] yang sama. */
    fun start(owner: Context) {
        owners = owners + owner
        val msm = manager(owner)
        val permit = ComponentName(owner, MediaListener::class.java)
        msm.removeOnActiveSessionsChangedListener(onSessions)
        try {
            msm.addOnActiveSessionsChangedListener(onSessions, permit, main)
            watch(msm.getActiveSessions(permit))
        } catch (e: SecurityException) {
            Log.w("Lirika", "Akses notifikasi belum diizinkan: ${e.message}")
            watch(emptyList())
        }
    }

    fun stop(owner: Context) {
        owners = owners - owner
        if (owners.isNotEmpty()) return
        manager(owner).removeOnActiveSessionsChangedListener(onSessions)
        watch(emptyList())
        main.removeCallbacks(publishTrack)
    }

    private fun manager(ctx: Context) = ctx.applicationContext.getSystemService(MediaSessionManager::class.java)

    private fun watch(all: List<MediaController>) {
        watched.forEach { (c, cb) -> c.unregisterCallback(cb) }
        watched = all.filter { it.packageName in PLAYERS }.map { c ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = push()
                override fun onMetadataChanged(metadata: MediaMetadata?) = push()
                override fun onSessionDestroyed() = push()
            }
            c.registerCallback(cb, main)
            c to cb
        }
        push()
    }

    /** Yang sedang bunyi menang; kalau semua jeda, yang paling atas menurut sistem. */
    private fun current(): MediaController? {
        val all = watched.map { it.first }
        return all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: all.firstOrNull { it.metadata != null }
    }

    private fun push() {
        val ps = current()?.playbackState
        val now = SystemClock.elapsedRealtime()
        Store.update { it.copy(playback = if (ps == null) it.playback.frozen(now) else ps.toPlayback(now)) }
        // Pemutar sering kirim judul dulu, durasi belakangan: tunggu sebentar biar lengkap.
        main.removeCallbacks(publishTrack)
        main.postDelayed(publishTrack, 300)
    }

    private fun Playback.frozen(now: Long) = copy(positionMs = at(now, 0), updatedAt = now, playing = false)

    private fun PlaybackState.toPlayback(now: Long) = Playback(
        positionMs = position.coerceAtLeast(0),
        updatedAt = if (lastPositionUpdateTime > 0) lastPositionUpdateTime else now,
        speed = if (playbackSpeed > 0) playbackSpeed else 1f,
        playing = state == PlaybackState.STATE_PLAYING,
    )

    private fun pushTrack() {
        val m = current()?.metadata ?: return
        val title = m.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().trim()
        if (title.isEmpty()) return
        val artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        LyricsLoader.onTrack(
            Track(
                title,
                artist.orEmpty().trim(),
                m.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty().trim(),
                m.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0),
            )
        )
        val art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART)
        Store.update { it.copy(art = art) }
    }
}
