# BMW TEAM BANGKA BELITUNG — Android Native

Aplikasi Android Native menggunakan Kotlin dan Jetpack Compose. Proyek berada di folder `android-app/` agar website yang ada di root repository tidak terganggu.

## Fondasi
- Kerangka login dengan pilihan Admin Pusat, Admin Cabang, Pelatih, dan Anggota/Atlet.
- Navigasi utama: Absensi, Uang Kas, Iuran, Anggota.
- Tema awal navy, cream, dan gold.

## Pendaftaran atlet — layar prototipe
- Admin Pusat: pengaturan cabang yang ditampilkan pada formulir, status buka/tutup, input URL pendaftaran, dan pratinjau QR dari URL.
- Calon atlet: formulir nama, tanggal lahir, nomor WhatsApp, dan pilihan cabang aktif.
- Admin Cabang: antrean persetujuan tahap pertama.
- Admin Pusat: antrean persetujuan akhir setelah lolos tahap cabang.
- Model domain menolak persetujuan pusat sebelum persetujuan cabang dan menyimpan identitas serta alasan penolakan.
- Akun hanya memenuhi syarat aktivasi setelah dua persetujuan tercatat.
- Unit test untuk aturan transisi persetujuan sudah ditambahkan.

## Batasan penting — belum siap operasional
Layar pendaftaran dan antrean saat ini masih prototipe lokal dengan data contoh. Formulir belum dikirim ke server, aksi persetujuan belum tersimpan ke database, belum ada autentikasi/otorisasi server, dan belum ada akun yang benar-benar dibuat atau diaktifkan. QR hanya dapat dipratinjau dari URL publik yang dimasukkan manual; belum ada layanan backend yang menerbitkan URL pendaftaran, penyimpanan konfigurasi cabang, unduh/berbagi QR, atau validasi token pendaftaran.

Login yang tersedia juga masih kerangka UI lokal, bukan autentikasi nyata. Fitur Absensi, Kas, dan Iuran belum terhubung ke backend.

## Build
Buka folder `android-app` melalui Android Studio dengan JDK 17, sinkronkan Gradle, lalu jalankan konfigurasi app. Unit test berada di `app/src/test`.
