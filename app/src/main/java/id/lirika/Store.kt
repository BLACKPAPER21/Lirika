package id.lirika

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import id.lirika.lyrics.LyricsLoader
import java.util.concurrent.CopyOnWriteArraySet

class LirikaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Fonts.init(this)
        LyricsLoader.init(this)
    }
}

/**
 * Satu-satunya sumber kebenaran. Nilainya immutable; ditulis hanya dari main thread,
 * boleh dibaca dari thread mana pun (server web).
 */
object Store {
    private lateinit var prefs: SharedPreferences
    private lateinit var offsets: SharedPreferences
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    @Volatile var state = AppState()
        private set

    @Volatile var settings = Settings()
        private set

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        offsets = ctx.getSharedPreferences("offsets", Context.MODE_PRIVATE)
        settings = Settings.load(prefs)
        settings.save(prefs)
    }

    fun observe(l: () -> Unit) { listeners.add(l) }
    fun unobserve(l: () -> Unit) { listeners.remove(l) }

    fun update(change: (AppState) -> AppState) = onMain {
        val next = change(state)
        if (next != state) {
            state = next
            listeners.forEach { it() }
        }
    }

    fun set(change: (Settings) -> Settings) = onMain {
        val next = change(settings).sane()
        if (next != settings) {
            settings = next
            next.save(prefs)
            listeners.forEach { it() }
        }
    }

    fun offsetFor(track: Track): Long = offsets.getLong(track.key, 0)

    fun setOffset(ms: Long, track: Track? = state.track) {
        if (track == null) return
        val value = ms.coerceIn(-60_000, 60_000)
        offsets.edit().apply { if (value == 0L) remove(track.key) else putLong(track.key, value) }.apply()
        update { if (it.track?.key == track.key) it.copy(offsetMs = value) else it }
    }

    fun positionNow(): Long = state.position(SystemClock.elapsedRealtime())

    /** Posisi asli di pemutar, tanpa geseran pengguna. */
    fun playerPosition(): Long = state.playback.at(SystemClock.elapsedRealtime(), state.track?.durationMs ?: 0)

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }
}
