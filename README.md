[![Lirika — Lirik melayang. Game jalan terus.](docs/preview/lirika.jpg)](https://github.com/BLACKPAPER21/Lirika/releases/latest)

<p align="center">
  <strong><a href="https://github.com/BLACKPAPER21/Lirika/releases/latest">Unduh APK untuk Android 8+</a></strong>
  &nbsp; · &nbsp;
  <a href="https://github.com/BLACKPAPER21/Lirika/raw/refs/heads/main/docs/preview/demo.mp4">Video demo (19 detik)</a>
  &nbsp; · &nbsp;
  <a href="#cara-pakai">Cara pakai</a>
</p>

**Lirika** menampilkan lirik di atas game dan aplikasi lain. Putar lagu di pemutar musik favoritmu, lalu kunci panel lirik supaya sentuhan tetap masuk ke game.

## Dari pemutar musik ke dalam game

| Nyalakan lirik | Pilih animasi | Lanjut main |
| :---: | :---: | :---: |
| ![Beranda Lirika dengan lirik dan kontrol sinkronisasi](docs/preview/beranda.webp) | ![Pilihan animasi dan efek partikel](docs/preview/efek.webp) | ![Panel lirik di atas game balap](docs/preview/game.webp) |

*Pratinjau desain Lirika 1.3 dari pen.dev.*

## Lirik yang ikut bergerak

Pilih salah satu dari **13 animasi** atau aktifkan mode **Acak**. Sesuaikan ukuran teks, warna baris aktif dan tidak aktif, dan latar panel. Ada empat tema bawaan — Senja, Rimba, Delima, dan Langit.

<p align="center">
  <a href="https://github.com/BLACKPAPER21/Lirika/raw/refs/heads/main/docs/preview/demo.mp4">
    <img src="docs/preview/aksi.webp" width="720" alt="Simulasi lirik dengan animasi Karaoke, Gebrak, dan Ombak">
  </a>
</p>

*Simulasi Siaran PC dengan lirik contoh. Klik animasi untuk membuka video lengkap tanpa suara.*

## Cara pakai

1. Buka [rilis terbaru](https://github.com/BLACKPAPER21/Lirika/releases/latest), unduh berkas `.apk` dari **Assets**, lalu pasang di HP.
2. Buka Lirika dan izinkan **Akses notifikasi** untuk mengenali lagu serta **Tampil di atas aplikasi** untuk menampilkan lirik.
3. Putar lagu, nyalakan **Lirik melayang**, lalu pilih **Kunci** sebelum kembali ke game. Untuk membuka kunci, gunakan notifikasi Lirika.

**Liriknya meleset?** Buka kunci dan tekan lama baris yang sedang dinyanyikan. Kalau judulnya keliru, gunakan **Cari lirik** untuk memilih versi yang sesuai.

### Siaran di OBS atau TikTok LIVE Studio

Hubungkan HP dan PC ke Wi-Fi pribadi yang sama. Aktifkan **Siaran PC** di Lirika, lalu tempel alamat yang muncul ke sumber browser di aplikasi siaran. Simpan alamat itu untukmu sendiri.

## Untuk pengembang

Lirika ditulis dalam Kotlin tanpa library tambahan. Kode aplikasi ada di [app/src/main](app/src/main).

### Build dan pasang

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
adb -d install -r app\build\outputs\apk\release\app-release.apk
```

`-d` berarti "HP yang tersambung USB", jadi tidak nyasar ke emulator.

Simpan cadangan `lirika-release.jks` dan `keystore.properties`. Tanpa keduanya, versi baru tidak bisa
dipasang menimpa versi lama. Jangan ikut dibagikan.

### Struktur proyek

- `media/`: tahu lagu apa yang diputar lewat MediaSession. Pemutar musik dikenali di `Players.kt`
- `lyrics/`: ambil dari LRCLIB, simpan di HP, baca format LRC
- `overlay/`: jendela melayang, latar (panel, kaca blur, lirik doang), animasi, notifikasi, tile, nyala otomatis
- `ui/`: layar aplikasi. Warna keempat tema (Senja, Rimba, Delima, Langit) ada di `Theme.kt`
- `web/` dan `assets/`: halaman untuk OBS / TikTok LIVE Studio di port 8787
- `fakeplayer/`: pemutar palsu untuk tes di emulator. Memakai package id Spotify, jangan dipasang di HP.

## Lisensi

[MIT](LICENSE). Lirik berasal dari [LRCLIB](https://lrclib.net) dan tetap milik pemegang haknya masing-masing.

Font Lora dan Source Sans 3 berlisensi SIL OFL 1.1, ikon [Lucide](https://lucide.dev) berlisensi ISC.
Teks lisensinya ada di `app/src/main/assets/`.
