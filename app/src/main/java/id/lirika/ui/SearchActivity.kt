package id.lirika.ui

import android.text.TextUtils
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Store
import id.lirika.Track
import id.lirika.lyrics.Hit
import id.lirika.lyrics.LyricsLoader
import id.lirika.lyrics.LyricsRepo

/** Cari manual di LRCLIB; pilihan disimpan sebagai lirik untuk lagu yang sedang diputar. */
class SearchActivity : Screen() {
    private var searchId = 0
    /** Lagu saat layar dibuka; tetap ini yang dipasangi lirik walau lagunya keburu ganti. */
    private val track: Track? = Store.state.track
    private val art = Store.state.art
    private lateinit var query: EditText
    private lateinit var results: LinearLayout

    override fun build(): View {
        results = column { }
        val page = page(header("Cari lirik"), column { pad(20, 0); stack(searchBox()) }) {
            stack(target(), 24)
            stack(results, 30)
        }
        if (query.text.isNotBlank()) search()
        return page
    }

    private fun searchBox() = row {
        background = rounded(skin.panel, 18)
        pad(4, 4)
        val clear = iconButton(R.drawable.lu_x, "Hapus tulisan", skin.redup, 19) { query.setText(""); edit() }
        query = EditText(context).apply {
            hint = "Judul dan artis"
            plain(18f, skin)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setText(track?.let { "${LyricsRepo.cleanTitle(it.title)} ${LyricsRepo.firstArtist(it.artist)}".trim() }.orEmpty())
            setSelection(text.length)
            setOnEditorActionListener { _, _, _ -> search(); true }
            addTextChangedListener(afterChange { clear.visibility = if (it.isEmpty()) View.INVISIBLE else View.VISIBLE })
        }
        clear.visibility = if (query.text.isEmpty()) View.INVISIBLE else View.VISIBLE
        side(iconButton(R.drawable.lu_search, "Cari", size = 21) { search() }, 48, 48)
        fill(query, height = 48)
        side(clear, 48, 48)
    }

    private fun target(): View {
        if (track == null) return note("Putar lagunya dulu, baru lirik pilihanmu bisa dipasang.", 16f)
        val cover = picture(R.drawable.lirika_logo).apply { scaleType = ImageView.ScaleType.CENTER_CROP; clipRound(15) }
        if (art != null) cover.setImageBitmap(art)
        val about = listOfNotNull(track.artist, track.durationMs.takeIf { it > 0 }?.let(::clock)).joinToString(DOT)
        return column {
            stack(text("Pilih lirik untuk lagu ini", 17f, skin.redup))
            stack(row {
                side(cover, 66, 66)
                fill(column {
                    stack(text(track.title, 22f, face = Fonts.bold).oneLine())
                    stack(note(about, 16f).oneLine(), 2)
                }, start = 15)
            }, 16)
        }
    }

    override fun onResume() {
        super.onResume()
        Store.update { it.copy(searching = true) }
    }

    override fun onPause() {
        Store.update { it.copy(searching = false) }
        super.onPause()
    }

    private fun keyboard() = getSystemService(InputMethodManager::class.java)

    private fun edit() {
        query.requestFocus()
        query.setSelection(query.text.length)
        keyboard().showSoftInput(query, 0)
    }

    private fun search() {
        val q = query.text.toString()
        if (q.isBlank()) return
        keyboard().hideSoftInputFromWindow(query.windowToken, 0)
        show { stack(note("Mencari…", 16f)) }
        val id = ++searchId
        LyricsLoader.search(q) { result ->
            runOnUiThread { if (id == searchId && !isDestroyed) show { outcome(result) } }
        }
    }

    private fun show(fill: LinearLayout.() -> Unit) {
        results.removeAllViews()
        results.fill()
    }

    private fun LinearLayout.outcome(result: Result<List<Hit>>) {
        val hits = result.getOrDefault(emptyList())
        when {
            result.isFailure -> {
                stack(status(R.drawable.lu_cloud_off, skin.peringatan, "Gagal mencari lirik", "Periksa koneksi internet, lalu coba cari lagi."))
                stack(button("Coba lagi") { search() }, 28)
            }
            hits.isEmpty() -> {
                stack(status(R.drawable.lu_search_x, skin.ikon, "Lirik tidak ditemukan", "Cek ejaan atau coba cari dengan judul lagunya saja."))
                stack(button("Ubah pencarian") { edit() }, 28)
            }
            else -> {
                stack(row { fill(heading("${hits.size} hasil", 20f)); side(note("Ketuk untuk memasang")) })
                hits.forEachIndexed { i, h -> stack(hitRow(h), if (i == 0) 16 else 11) }
            }
        }
    }

    private fun hitRow(h: Hit): View = column {
        background = ripple(rounded(skin.panel, 18))
        pad(16, 13, 18, 14)
        val synced = h.lyrics.synced.isNotBlank()
        val kind = if (synced) "Sinkron" else if (h.lyrics.instrumental) "Instrumental" else "Teks saja"
        val about = listOf(h.artist, h.album, clock(h.durationSec.toLong() * 1000)).filter { it.isNotBlank() }.joinToString(DOT)
        stack(row {
            fill(text(h.title, 17f).oneLine())
            side(icon(R.drawable.lu_chevron_right, skin.redup), 18, 18, start = 12)
        })
        stack(row {
            fill(note(about).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
            side(text(kind, 15f, if (synced) skin.aktif else skin.redup), start = 12)
        }, 7)
        onTap { choose(h) }
    }

    private fun choose(h: Hit) {
        if (track == null) return toast("Belum ada lagu yang diputar")
        LyricsLoader.choose(track, h.lyrics)
        // Dibuka dari beranda: beranda yang memberi tahu. Dari overlay tidak ada beranda, jadi pakai toast.
        if (callingActivity != null) setResult(RESULT_OK) else toast("Lirik dipasang")
        finish()
    }

    private companion object { const val DOT = "  ·  " }
}
