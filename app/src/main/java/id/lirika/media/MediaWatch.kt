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
    private val main = Handler(Looper.getMainLooper())
    private val publishTrack = Runnable { pushTrack() }
    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { watch(it.orEmpty()) }
    private var owners: Set<Context> = emptySet()
    private var labels: Map<String, String> = emptyMap()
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

    /** Putar lagu yang sedang diikuti dari [ms]. */
    fun playFrom(ms: Long) { current()?.transportControls?.run { seekTo(ms); play() } }

    private fun manager(ctx: Context) = ctx.applicationContext.getSystemService(MediaSessionManager::class.java)

    private fun watch(all: List<MediaController>) {
        watched.forEach { (c, cb) -> c.unregisterCallback(cb) }
        watched = wanted(all).map { c ->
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

    /** Pemutar musik didahulukan; aplikasi lain cuma ikut kalau pengguna memintanya. */
    private fun wanted(all: List<MediaController>): List<MediaController> {
        val ctx = owners.firstOrNull() ?: return emptyList()
        val (music, other) = all.filter { it.packageName != ctx.packageName }.partition { Players.isMusic(ctx, it.packageName) }
        val list = if (Store.settings.allPlayers) music + other else music
        labels = list.associate { it.packageName to Players.label(ctx, it.packageName) }
        return list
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
        val player = current() ?: return
        val m = player.metadata ?: return
        val title = m.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (title.isNullOrBlank()) return
        val artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        LyricsLoader.onTrack(
            Track(
                title.trim(),
                artist.orEmpty().trim(),
                m.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty().trim(),
                m.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0),
            ).tidy()
        )
        val art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        Store.update { it.copy(art = art, source = labels[player.packageName].orEmpty()) }
    }
}
