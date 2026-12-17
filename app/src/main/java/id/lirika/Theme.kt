package id.lirika

private fun c(rgb: Long) = (0xFF000000 or rgb).toInt()

/** Tema warna aplikasi, persis variabel di berkas desain lirika.pen. */
enum class Theme(
    val label: String,
    /** Latar layar, dan warna tulisan di atas [aksi]. */
    val dasar: Int,
    val panel: Int,
    val kontrol: Int,
    val teks: Int,
    val redup: Int,
    val aksi: Int,
    val ikon: Int,
    val aktif: Int,
    val peringatan: Int,
    /** Latar pilihan yang sedang dipakai. */
    val pilih: Int,
    /** Baris lirik yang sedang dinyanyikan. */
    val lirik: Int,
    /** Tulisan di atas foto dan overlay. */
    val foto: Int,
    val overlay: Int,
    val overlayName: String,
    val lirikName: String,
) {
    SENJA("Senja", c(0x101222), c(0x1D2036), c(0x30354F), c(0xFFF7E9), c(0xB9BDD6), c(0xFFC55F), c(0xC0AEFF), c(0x79E1BF),
        c(0xFF907D), c(0x473623), c(0xFFC55F), c(0xFFF7E9), c(0x101222), "Biru malam", "Emas senja"),
    RIMBA("Rimba", c(0x091C19), c(0x132F29), c(0x20463D), c(0xEEFFF6), c(0xAACBC0), c(0xB9EF76), c(0x72DECA), c(0x80E5AF),
        c(0xFF9987), c(0x324B28), c(0xC6F98B), c(0xF4FFF6), c(0x091C19), "Pinus", "Hijau rimba"),
    DELIMA("Delima", c(0x200F1B), c(0x371C2F), c(0x502B42), c(0xFFF1F3), c(0xE0B8CA), c(0xFF95AA), c(0xFFC39E), c(0x8AE4C7),
        c(0xFFAB78), c(0x5B2239), c(0xFFAFBF), c(0xFFF4F7), c(0x200F1B), "Anggur", "Merah delima"),
    LANGIT("Langit", c(0xEFF4FD), c(0xFFFFFF), c(0xDDE8FA), c(0x10274C), c(0x4D6281), c(0x2655D6), c(0x5148B6), c(0x00765F),
        c(0xBB3B36), c(0xD7E5FF), c(0xA6DAFF), c(0xF6FAFF), c(0x10274C), "Biru tinta", "Biru langit");

    val light: Boolean get() = this == LANGIT

    /** Overlay selalu gelap, jadi ikonnya butuh warna dari tema gelap. */
    val onOverlay: Theme get() = if (light) SENJA else this
}
