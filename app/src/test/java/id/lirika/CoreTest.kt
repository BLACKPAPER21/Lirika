package id.lirika

import id.lirika.lyrics.Hit
import id.lirika.lyrics.Lrc
import id.lirika.lyrics.LrcLine
import id.lirika.lyrics.Lyrics
import id.lirika.lyrics.LyricsRepo
import id.lirika.overlay.Glass
import id.lirika.overlay.Kinetic
import id.lirika.overlay.LyricsView
import id.lirika.ui.Colors
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class LrcTest {
    @Test fun `hasil sinkron manual terbaca kembali persis`() {
        val l = listOf(LrcLine(0, "awal"), LrcLine(61_007, "[Reff] dua"), LrcLine(754_321, "akhir"))
        assertEquals(l, Lrc.parse(Lrc.format(l)))
    }

    @Test fun `lirik polos diberi waktu perkiraan`() {
        val l = Lrc.estimate(Lrc.plain("pendek\n\nbaris yang jauh lebih panjang\nakhir"), 100_000)
        assertEquals(listOf("pendek", "baris yang jauh lebih panjang", "akhir"), l.map { it.text })
        assertEquals(8_000, l.first().timeMs)
        assertTrue(l.zipWithNext().all { (a, b) -> a.timeMs < b.timeMs } && l.last().timeMs < 94_000)
        assertTrue(Lrc.estimate(Lrc.plain("x"), 0).isEmpty()) // durasi belum diketahui: tetap polos
        assertTrue(Lrc.estimate(emptyList(), 100_000).isEmpty())
    }

    @Test fun `stempel ganda, panjang pecahan, dan urutan`() {
        val l = Lrc.parse("[ti:Judul]\n[00:10.5][00:02.25]Ref\n[00:05.123]  Dua  kata \n[01:00]Akhir")
        assertEquals(listOf(
            LrcLine(2250, "Ref"), LrcLine(5123, "Dua kata"), LrcLine(10500, "Ref"), LrcLine(60000, "Akhir")), l)
    }

    @Test fun `offset positif memajukan lirik, stempel kata dibuang`() {
        assertEquals(listOf(LrcLine(0, "a"), LrcLine(9500, "halo dunia")),
            Lrc.parse("[offset:+500]\r\n[00:00.10]a\r\n[00:10.00]<00:10.00>halo <00:10.50>dunia"))
    }

    @Test fun `baris rusak diabaikan`() {
        assertEquals(emptyList<LrcLine>(), Lrc.parse("halo\n[xx:yy]z\n[00:]\n\n[99999:00]a"))
        assertEquals(emptyList<LrcLine>(), Lrc.parse(""))
    }

    @Test fun `lirik jebakan raksasa dipangkas`() {
        val bomb = "[0:0]".repeat(10_000) + "x".repeat(50_000)
        for (l in listOf(Lrc.parse(bomb), Lrc.plain("${"y".repeat(9_000)}\n".repeat(5_000)))) {
            assertEquals(Lrc.MAX_LINES, l.size)
            assertEquals(Lrc.MAX_TEXT, l.maxOf { it.text.length })
        }
    }

    @Test fun `baris aktif di semua tepi`() {
        val l = Lrc.parse("[00:01]a\n[00:02]b\n[00:03]c")
        assertEquals(listOf(-1, 0, 0, 1, 2, 2), listOf(999L, 1000, 1999, 2000, 3000, 99999).map { Lrc.activeIndex(l, it) })
        assertEquals(-1, Lrc.activeIndex(emptyList(), 5))
    }
}

class ModelTest {
    @Test fun `posisi berjalan, jeda, kecepatan, dan batas durasi`() {
        val p = Playback(10_000, 1_000, 1f, true)
        assertEquals(12_000, p.at(3_000, 0))
        assertEquals(10_000, p.copy(playing = false).at(3_000, 0))
        assertEquals(13_000, p.copy(speed = 1.5f).at(3_000, 0))
        assertEquals(11_000, p.at(3_000, 11_000))
        assertEquals(10_000, p.at(500, 0)) // jam pemutar sedikit di depan
        assertEquals(0, AppState(playback = p, offsetMs = -50_000).position(3_000))
    }

    @Test fun `kunci lagu tidak peka huruf dan spasi`() {
        assertEquals(Track("Hari  Ini ", "A").key, Track("hari ini", "a").key)
        assertNotEquals(Track("a", "b").key, Track("a", "c").key)
    }

    @Test fun `file tanpa tag dirapikan, yang bertag dibiarkan`() {
        fun tidy(title: String, artist: String) = Track(title, artist).tidy().let { it.artist to it.title }
        assertEquals("Tulus" to "Hati-Hati di Jalan", tidy("01 - Tulus - Hati-Hati di Jalan.mp3", "<unknown>"))
        assertEquals("" to "Monokrom", tidy("03. Monokrom.flac", ""))
        assertEquals("" to "99", tidy("99", "Unknown Artist"))
        assertEquals("Nena" to "01 - 99.mp3", tidy("01 - 99.mp3", "Nena"))
    }

    @Test fun `durasi membedakan rekaman, durasi nol berarti belum tahu`() {
        val a = Track("x", "y", durationMs = 200_000)
        assertTrue(a.copy(durationMs = 201_000).isSameRecording(a))
        assertTrue(a.copy(durationMs = 0).isSameRecording(a))
        assertFalse(a.isSameRecording(a.copy(durationMs = 0))) // durasi baru datang: cari ulang
        assertFalse(a.copy(durationMs = 260_000).isSameRecording(a))
        assertFalse(a.isSameRecording(null))
    }

    @Test fun `mode acak memakai semua gaya dan tidak berurutan sama`() {
        for (seed in listOf(0, 7, -123, Int.MIN_VALUE, Int.MAX_VALUE)) {
            val s = (0..40).map { Style.RANDOM.forLine(it, seed) }
            assertFalse(Style.RANDOM in s)
            assertEquals(Style.entries.size - 1, s.toSet().size)
            assertTrue(s.zipWithNext().all { (a, b) -> a != b })
        }
        assertEquals(Style.WAVE, Style.WAVE.forLine(3, 9))
    }

    @Test fun `pindahan setelan transparan dari versi 1_0`() {
        assertEquals(Backdrop.CLEAR, Settings.backdropFrom(null, true))
        assertEquals(Backdrop.PANEL, Settings.backdropFrom(null, false))
        assertEquals(Backdrop.GLASS, Settings.backdropFrom("GLASS", true))
        assertEquals(Backdrop.PANEL, Settings.backdropFrom("ngawur", false))
    }

    @Test fun `lirik doang menyembunyikan kartu tanpa mengubah setelannya`() {
        val s = Settings(backdrop = Backdrop.LYRICS, showCard = true)
        assertFalse(s.cardVisible)
        assertTrue(s.transparent)
        assertTrue(s.copy(backdrop = Backdrop.CLEAR).cardVisible)
    }

    @Test fun `kaca tanpa blur lebih pekat daripada dengan blur`() {
        for (o in 0..100) {
            val blur = Glass.tint(Backdrop.GLASS, o, blur = true)
            val fallback = Glass.tint(Backdrop.GLASS, o, blur = false)
            assertTrue(fallback > blur && fallback < 255)
        }
        assertEquals(0, Glass.tint(Backdrop.LYRICS, 100, true))
        assertEquals(255, Glass.tint(Backdrop.PANEL, 100, false))
    }

    @Test fun `kata terakhir domino selalu sempat muncul`() {
        for (words in listOf(0, 1, 5, 15, 80)) for (sing in listOf(200L, 900, 3600, 7000)) {
            assertTrue((words - 1) * Kinetic.dominoGap(words, sing) < sing * 0.61f)
        }
    }

    @Test fun `tulisan selalu kontras dengan warna aktif`() {
        assertEquals(0xFF0B0F1A.toInt(), contrastOn(0xFFFFC53D.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), contrastOn(0xFF101B33.toInt()))
    }

    @Test fun `jendela tetap di layar setelah rotasi`() {
        val b = Bounds(900, 2000, 1000, 500).clamp(2400, 1080, 300, 200)
        assertEquals(Bounds(900, 580, 1000, 500), b)
        assertEquals(Bounds(0, 0, 300, 200), Bounds(-50, -50, 10, 10).clamp(1080, 2400, 300, 200))
        assertEquals(Bounds(0, 0, 200, 100), Bounds(5, 5, 999, 999).clamp(200, 100, 300, 200))
    }

    @Test fun `setelan dirapikan ke rentang aman`() {
        val s = Settings(opacity = 0, bgOpacity = 900, fontSp = 1, followTheme = false, pickedText = 0x00FF00).sane()
        assertEquals(listOf(20, 100, 12), listOf(s.opacity, s.bgOpacity, s.fontSp))
        assertEquals(0xFF00FF00.toInt(), s.textColor)
        assertEquals(8, s.webToken.length)
        assertEquals(s.webToken, s.sane().webToken)
    }

    @Test fun `warna lirik ikut tema sampai pengguna memilih sendiri`() {
        val s = Settings(theme = Theme.RIMBA)
        assertEquals(listOf(Theme.RIMBA.foto, Theme.RIMBA.lirik, Theme.RIMBA.overlay), listOf(s.textColor, s.accentColor, s.bgColor))
        val own = s.pickAccent(0xFF123456.toInt())
        assertEquals(listOf(Theme.RIMBA.foto, 0xFF123456.toInt()), listOf(own.textColor, own.accentColor))
        assertEquals(0xFF123456.toInt(), own.copy(theme = Theme.LANGIT).accentColor)
        assertEquals(Theme.RIMBA.lirik, own.copy(followTheme = true).accentColor)
        assertEquals(Theme.LANGIT.overlay, s.pickBg(Theme.RIMBA.overlay).copy(theme = Theme.LANGIT).bgColor)
        assertEquals(0xFF000000.toInt(), s.pickBg(0xFF000000.toInt()).sane().bgColor)
    }

    @Test fun `warna baris tidak aktif berdiri sendiri`() {
        val pink = 0xFFFF8FB8.toInt()
        val s = Settings(theme = Theme.RIMBA).pickRest(pink)
        assertEquals(listOf(Theme.RIMBA.foto, pink, Theme.RIMBA.lirik), listOf(s.textColor, s.restColor, s.accentColor))
        assertEquals(pink, s.pickText(0xFF123456.toInt()).pickAccent(0xFF123456.toInt()).restColor)
        // Warna lama tidak muncul lagi setelah sempat ikut tema.
        assertEquals(Theme.RIMBA.foto, s.copy(followTheme = true).pickAccent(pink).restColor)
    }

    @Test fun `efek yang baru dipilih diputar dari awal`() {
        assertEquals(0, LyricsView.replayed(3_000, 0, Style.ZOOM))
        assertEquals(400, LyricsView.replayed(3_000, 400, Style.ZOOM))
        assertEquals(100, LyricsView.replayed(100, 9_000, Style.ZOOM)) // baris berikutnya kembali normal
        assertEquals(3_000, LyricsView.replayed(3_000, 1_000, Style.KARAOKE)) // sudah menyusul lagunya
    }

    @Test fun `pratinjau bangun di akhir lagu, tidak berputar setelahnya`() {
        assertEquals(4_000, LyricsView.wakeIn(20_000, 16_000))
        assertEquals(Long.MAX_VALUE, LyricsView.wakeIn(20_000, 20_000))
        assertEquals(Long.MAX_VALUE, LyricsView.wakeIn(0, 5_000)) // durasi tidak diketahui
    }

    @Test fun `warna bawaan 1_x ikut tema, warna pilihan sendiri tetap`() {
        val old = Settings(pickedText = 0xFFF6F1E4.toInt(), pickedAccent = 0xFFFFC53D.toInt(), pickedBg = 0xFF101B33.toInt())
        assertEquals(listOf(Theme.SENJA.lirik, Theme.SENJA.overlay), old.fromBeforeThemes().let { listOf(it.accentColor, it.bgColor) })
        val own = old.copy(pickedAccent = 0xFF7CC8FF.toInt(), pickedBg = 0xFF222222.toInt()).fromBeforeThemes()
        assertEquals(listOf(0xFFF6F1E4.toInt(), 0xFF7CC8FF.toInt(), 0xFF222222.toInt()), listOf(own.textColor, own.accentColor, own.bgColor))
    }

    @Test fun `warna gelap diganti di atas foto, warna terang tetap`() {
        val navy = 0xFF101C3C.toInt()
        val pink = 0xFFFF6FAE.toInt()
        val s = Settings(theme = Theme.LANGIT).pickText(navy).pickAccent(pink).onDark()
        assertEquals(Theme.LANGIT.foto to pink, s.textColor to s.accentColor)
        assertEquals(Theme.LANGIT.lirik, Settings(theme = Theme.LANGIT).pickAccent(navy).onDark().accentColor)
    }

    @Test fun `kode warna`() {
        assertEquals(0xFFFF7A59.toInt(), Colors.parseHex(" #ff7a59 "))
        assertNull(Colors.parseHex("#ff7a5"))
        assertNull(Colors.parseHex("zzzzzz"))
    }
}

class LyricsRepoTest {
    @get:Rule val tmp = TemporaryFolder()
    private val track = Track("Lagu (feat. B) - Remastered 2011", "A, B", "Alb", 200_000)

    private fun hit(synced: String?, plain: String? = "teks", dur: Double = 200.0) = JSONObject()
        .put("trackName", "Lagu").put("artistName", "A").put("duration", dur)
        .put("syncedLyrics", synced ?: JSONObject.NULL).put("plainLyrics", plain ?: JSONObject.NULL)

    @Test fun `hasil pas disimpan, panggilan kedua tanpa internet`() {
        val urls = mutableListOf<String>()
        val repo = LyricsRepo(tmp.root) { urls += it; hit("[00:01]x").toString() }
        assertEquals("[00:01]x", repo.load(track)!!.synced)
        assertTrue(urls.single().contains("/get?") && urls.single().contains("duration=200"))
        val offline = LyricsRepo(tmp.root) { throw IOException("mati") }
        assertEquals("[00:01]x", offline.load(track.copy(title = track.title.uppercase()))!!.synced)
    }

    @Test fun `404 lanjut ke pencarian dengan judul bersih`() {
        var searchUrl = ""
        val repo = LyricsRepo(tmp.root) {
            if ("/get?" in it) null else { searchUrl = it; JSONArray().put(hit("[00:09]jauh", dur = 260.0)).put(hit("[00:01]dekat", dur = 203.0)).toString() }
        }
        assertEquals("[00:01]dekat", repo.load(track)!!.synced)
        assertTrue(searchUrl, searchUrl.endsWith("track_name=Lagu&artist_name=A"))
    }

    @Test fun `judul ala YouTube dipecah kalau nama kanal tidak ketemu`() {
        val urls = mutableListOf<String>()
        val repo = LyricsRepo(tmp.root) { urls += it; if ("artist_name=Adele&" in "$it&") JSONArray().put(hit("[00:01]x")).toString() else if ("/get?" in it) null else "[]" }
        assertEquals("[00:01]x", repo.load(Track("Adele - Hello (Official Music Video)", "Kanal", durationMs = 200_000))!!.synced)
        assertTrue(urls.last(), urls.last().endsWith("track_name=Hello&artist_name=Adele"))
    }

    @Test fun `durasi meleset jatuh ke teks polos, terlalu jauh ditolak`() {
        fun h(d: Double) = Hit("", "", "", d, Lyrics("[00:01]x\n[00:02]y", ""))
        assertEquals(Lyrics("", "x\ny"), LyricsRepo.best(listOf(h(210.0)), 200_000))
        assertNull(LyricsRepo.best(listOf(h(300.0)), 200_000))
        assertEquals("[00:01]x\n[00:02]y", LyricsRepo.best(listOf(h(300.0)), 0)!!.synced)
    }

    @Test fun `gangguan jaringan bukan berarti lirik tidak ada`() {
        assertThrows(IOException::class.java) { LyricsRepo(tmp.root) { throw IOException("x") }.load(track) }
        assertThrows(IOException::class.java) { LyricsRepo(tmp.root) { "<html>" }.load(track) }
        assertNull(LyricsRepo(tmp.root) { if ("/get?" in it) null else "[]" }.load(track))
        assertEquals(0, tmp.root.listFiles()!!.size)
    }

    @Test fun `cache rusak dibuang dan diambil ulang`() {
        LyricsRepo(tmp.root) { hit("[00:01]lama").toString() }.load(track)
        tmp.root.listFiles()!!.single().writeText("{rusak")
        assertEquals("[00:01]baru", LyricsRepo(tmp.root) { hit("[00:01]baru").toString() }.load(track)!!.synced)
    }

    @Test fun `null dari JSON tidak jadi teks null`() {
        val repo = LyricsRepo(tmp.root) { if ("/get?" in it) null else JSONArray().put(hit(null, null)).toString() }
        assertNull(repo.load(track))
        assertEquals(0, repo.search("x").size)
        assertEquals(0, repo.search("  ").size)
    }

    @Test fun `judul dan artis dibersihkan`() {
        assertEquals("Lagu", LyricsRepo.cleanTitle(track.title))
        assertEquals("Lagu", LyricsRepo.cleanTitle("Lagu (Official Music Video)"))
        assertEquals("Without You", LyricsRepo.cleanTitle("Without You"))
        assertEquals("(Remastered)", LyricsRepo.cleanTitle("(Remastered)"))
        assertEquals("Tulus", LyricsRepo.firstArtist("Tulus - Topic"))
        assertEquals("Raisa", LyricsRepo.firstArtist("Raisa & Isyana"))
    }
}
