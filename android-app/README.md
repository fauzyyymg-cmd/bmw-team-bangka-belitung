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


## Batch implementation update
- Added role-aware module screens for Attendance, Cash Ledger, Monthly Dues, and Members.
- Attendance: authorized roles can create a local QR preview; Central Admin alone can mark a combined inter-branch session.
- Cash: local-session income/expense entry, automatic balance calculation, and role-based management visibility (Central/Branch Admin only).
- Dues: local-session monthly amount and paid/unpaid records, with outstanding calculation.
- Members: registration hub remains available under the Members tab.
- Added unit tests for cash calculations, branch scoping, dues arrears, and access rules.
- IMPORTANT: these screens currently keep data in in-memory Compose state for demonstration. They are not yet connected to central persistence, login/authentication, camera scanning, public registration links, or cross-device synchronization. They must not be treated as production-ready records.


## Local persistence and application contracts — latest batch
- Added an on-device SQLite database for cash transactions, monthly dues records, and attendance sessions.
- Cash and dues entries reload from SQLite after app restart; attendance sessions and QR payloads are stored locally.
- Dues records include cash/transfer payment method metadata.
- Added authenticated-session and repository interfaces for future server integration, plus a branch-scope access policy and unit tests.
- This is durable device-local storage only. It is not the central cloud database and does not synchronize branches or devices. Login remains a demo-only screen. Server-side identity, role enforcement, branch authorization, payment verification, and QR attendance scanning are not yet operational.

- SQLite schema version 2 adds a local member directory for Atlet, Pelatih, and Pengurus, with basic profile fields and active/inactive status.
- Member directory entries can be created and status-toggled in the local prototype. Branch scoping is not secure until the signed-in branch is supplied by a server-authenticated session.


## Android Gradle module configuration

The app module uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17, compile SDK 35, and minimum SDK 26. Compose, Material 3, coroutines, OkHttp, and BuildConfig generation are declared in `app/build.gradle.kts`. The app module Gradle file was repaired in the latest source commit because it previously contained Kotlin HTTP-client source instead of a Gradle build script. A successful Android build has not yet been run in this environment.

## Central API configuration

The Android client reads its central API URL from the Gradle property `BMW_API_BASE_URL`.
Set it in a local `android-app/gradle.properties` file (do not commit production
secrets or private deployment credentials):

```properties
BMW_API_BASE_URL=https://your-deployed-api.example
```

The value must use HTTPS. If it is blank or uses HTTP, the API client deliberately
reports that the server is not configured. The backend must be deployed and its
PostgreSQL migrations applied before real login can work. The remote authentication
repository currently parses the backend `POST /auth/login` response; the screen
is still a preview until it is connected to this repository and a live server.
