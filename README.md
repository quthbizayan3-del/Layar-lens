# LayarLens

Aplikasi Android: tahan area transparan di layar selama 2 detik, lalu isi layar dipindai
dan dijelaskan Claude di panel melayang (terjemahan, ringkasan, identifikasi benda, dll).

## Cara build
1. Buka folder ini di Android Studio, tunggu Gradle sync selesai
   (kalau diminta upgrade plugin Gradle/Kotlin, boleh disetujui).
2. Sambungkan HP Android 11 ke atas (USB debugging aktif), lalu Run.
3. Buka LayarLens, isi Kunci API Anthropic (buat di console.anthropic.com), tekan Simpan.
4. Tekan "Buka pengaturan aksesibilitas", cari LayarLens, aktifkan.
5. Area biru transparan muncul. Atur posisinya di aplikasi, lalu matikan centang
   "Tampilkan area pemicu" supaya benar-benar tak terlihat.
6. Tahan area itu 2 detik. HP bergetar sebentar, lalu panel hasil muncul dari bawah.

## Catatan
- Android 13+: kalau LayarLens diinstal dari file APK (bukan lewat Android Studio) dan tombol
  aksesibilitasnya abu-abu, buka Info Aplikasi > titik tiga > "Izinkan pengaturan terbatas".
- Aplikasi yang memblokir screenshot (bank, ujian online, DRM) menghasilkan gambar hitam.
- Ketukan singkat di area pemicu tidak diteruskan ke aplikasi di bawahnya (area kecil, 64dp).
- Setiap pindai mengirim satu gambar ke Claude API dan memakai kuota/biaya API kamu.
- Ganti model di ClaudeClient.kt (MODEL). Lama tahan dan ukuran area di Prefs.kt.
- Kunci API disimpan di SharedPreferences privat aplikasi. Untuk rilis serius,
  pindahkan ke Android Keystore atau lewat server sendiri.
- Kode ini belum dikompilasi atau diuji di perangkat, jadi kemungkinan ada penyesuaian kecil.
