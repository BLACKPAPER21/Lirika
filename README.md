# Lirika

Lirik sinkron yang melayang di atas game dan aplikasi lain. Kotlin, Android 8 ke atas, tanpa library tambahan.

## Build dan pasang

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
adb -d install -r app\build\outputs\apk\release\app-release.apk
```

`-d` berarti "HP yang tersambung USB", jadi tidak nyasar ke emulator.

Simpan cadangan `lirika-release.jks` dan `keystore.properties`. Tanpa keduanya, versi baru tidak bisa
dipasang menimpa versi lama. Jangan ikut dibagikan.

## Bagian-bagiannya

- `media/`: tahu lagu apa yang diputar (Spotify, YouTube Music) lewat MediaSession
- `lyrics/`: ambil dari LRCLIB, simpan di HP, baca format LRC
- `overlay/`: jendela melayang, latar (panel, kaca blur, lirik doang), animasi, notifikasi, tile, nyala otomatis
- `web/` dan `assets/`: halaman untuk OBS / TikTok LIVE Studio di port 8787
- `fakeplayer/`: pemutar palsu untuk tes di emulator. Memakai package id Spotify, jangan dipasang di HP.

## Lisensi

[MIT](LICENSE). Lirik berasal dari [LRCLIB](https://lrclib.net) dan tetap milik pemegang haknya masing-masing.
