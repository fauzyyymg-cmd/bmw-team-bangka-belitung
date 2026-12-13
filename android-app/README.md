# BMW TEAM BANGKA BELITUNG — Android Native

Aplikasi Android Native menggunakan Kotlin dan Jetpack Compose. Proyek ini berada di folder `android-app/` agar website yang sudah ada di root repository tidak terganggu.

## Fondasi saat ini
- Struktur proyek Android Gradle.
- Tema visual awal navy, cream, dan gold.
- Kerangka login dengan pilihan jenis akun: Admin Pusat, Admin Cabang, Pelatih, Anggota/Atlet.
- Navigasi bawah empat menu: Absensi, Uang Kas, Iuran, Anggota.
- Kerangka layar awal tiap menu.

## Alur pendaftaran atlet — model domain awal
Pendaftaran melalui link/QR yang dibuat Admin Pusat/Provinsi menggunakan dua tahap persetujuan:
1. Calon atlet mengirim formulir dan memilih cabang yang dibuka untuk pendaftaran.
2. Admin Cabang dari cabang terpilih memeriksa dan menyetujui/menolak.
3. Jika disetujui, pengajuan masuk antrean Admin Pusat/Provinsi.
4. Admin Pusat/Provinsi memberi persetujuan akhir atau menolak.
5. Akun hanya boleh diaktifkan setelah kedua persetujuan tercatat. Penolakan menyimpan identitas peninjau dan alasan.

Implementasi saat ini baru berupa model alur Kotlin dan unit test untuk aturan transisi. Belum ada layar antrean admin, formulir pendaftaran, generator QR/link, autentikasi, database, atau penyimpanan persetujuan secara permanen.

## Status fondasi dan batasan
Login saat ini hanya kerangka UI lokal, belum melakukan autentikasi nyata. Belum ada backend/database, pembuatan akun, QR scanner/generator, tautan absensi, transaksi, atau sinkronisasi. Seluruh fitur operasional perlu dibangun dan diuji sebelum aplikasi dipakai.

## Build
Buka folder `android-app` melalui Android Studio, gunakan JDK 17, lalu sinkronkan Gradle dan jalankan konfigurasi app. Unit test tersedia pada source set `app/src/test`.
