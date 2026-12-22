# Hand Hygiene Monitor

Aplikasi Android **offline-first** untuk mencatat, memantau, menganalisis, dan mengekspor laporan observasi kepatuhan kebersihan tangan (*hand hygiene*) tenaga kesehatan di rumah sakit dalam format Excel (`.xlsx`).

> **Catatan singkat:** Dirancang khusus agar mudah dibaca & dioperasikan oleh pengamat non-teknis (bahasa Indonesia, teks ≥ 16sp, tombol ≥ 48dp), **100% tanpa internet**, dan **tanpa menyimpan data identitas pasien**.

---

## Unduh & Install APK

File APK siap pakai tersedia di folder [`releases/`](releases/):

| Atribut | Nilai |
|---|---|
| **File APK** | [`releases/HandHygieneMonitor-v1.1.0.apk`](releases/HandHygieneMonitor-v1.1.0.apk) |
| **Versi Aplikasi** | `1.1.0` (`versionCode: 2`) |
| **Ukuran** | `17.34 MB` (`18,179,879` bytes) |
| **Package ID** | `id.handhygiene.monitor` |
| **Tipe Build** | Debug lokal (siap install langsung / uji lapangan) |
| **SHA-256** | `838F006FF15B79C3EC57648054826F196D5B3B63DCE643111C65FB9467D4AFBE` |

*(Tips untuk GitHub: file ini berukuran 17.34 MB, jadi bisa langsung di-commit di folder `releases/` atau diunggah ulang ke tab **Releases** di GitHub.)*

### Cara Install di HP Android
1. Unduh atau salin `HandHygieneMonitor-v1.1.0.apk` ke HP Android (mis. folder `Download/My App`).
2. Buka **File Manager** → ketuk file `.apk` tersebut.
3. Jika muncul peringatan izin instalasi dari sumber tidak dikenal, pilih **Izinkan / Tetap install**.
4. Saat memperbarui dari `v1.0.0` ke `v1.1.0`, **seluruh data lama tetap aman** (migrasi otomatis `v1 → v2`, tanpa menghapus histori).

---

## Kebutuhan Sistem (Android)

| Kebutuhan | Keterangan |
|---|---|
| **Versi Android Minimum** | **Android 8.0 Oreo (API 26)** ke atas |
| **Target / Compile SDK** | **Android 15 (API 35)** |
| **Koneksi Internet** | **Tidak diperlukan** (tidak meminta izin `INTERNET`) |
| **Akun / Login** | Tidak diperlukan |
| **Ruang Penyimpanan** | ± 50 MB untuk aplikasi & database lokal (lebih disarankan jika menyimpan banyak cadangan/laporan Excel) |
| **Izin Aplikasi** | Tanpa izin berbahaya. Penyimpanan file Excel/backup memakai Android Storage Access Framework (SAF). |
| **Zona Waktu Default** | `Asia/Jakarta` (WIB) — dapat diubah ke WITA/WIT/UTC di **Pengaturan** |

---

## Fitur Utama

- **Observasi WHO Five Moments (Multi-Momen)**
  - Profesi wajib (`Dokter`, `Perawat`, `Mahasiswa`, `Profesi Lainnya`); nama orang **opsional** dengan tombol **`Lewati nama`**.
  - Saran nama otomatis langsung saat mengetik (*autocomplete dropdown*, mis. mengetik `dr n` memunculkan `dr. Nurhadi`), *scoped* per profesi, tanpa *auto-merge*.
  - Checkbox multi-pilih untuk **5 Momen WHO** lengkap dengan tombol **`Pilih semua`** dan **`Hapus semua`**.
  - Metode kebersihan tangan memiliki opsi **`Handrub (alkohol)`**, **`Sabun dan air`**, dan **`[Tidak ada]`**:
    - Jika **≥ 1 momen dicentang** → wajib memilih `Handrub` atau `Sabun dan air`.
    - Jika **0 momen dicentang** → metode boleh kosong / `[Tidak ada]` (evaluasi 0/5 Tidak Patuh).
  - **Dialog Konfirmasi / Rekapitulasi** sebelum simpan agar pengguna dapat memeriksa ulang seluruh pilihan dan mencegah salah tekan.
- **Manajemen Tenaga Kesehatan**
  - Daftar dinamis (tambah, ubah, cari, filter profesi, nonaktifkan/aktifkan kembali).
  - Menonaktifkan tenaga kesehatan **tidak pernah menghapus** riwayat observasi lama.
- **Riwayat Harian**
  - Navigasi tanggal (`sebelumnya`, `berikutnya`, pemilih kalender) — pergantian hari tidak pernah menghapus data.
  - Otomatis menyegarkan tampilan saat melewati tengah malam (*on resume*).
  - Edit tanpa membuat duplikat & hapus aman dengan konfirmasi + **Urungkan (Undo)**.
- **Ringkasan (Dashboard)**
  - Filter periode: *Hari ini, Minggu ini, Bulan ini, Tahun ini, Semua waktu, Rentang khusus*.
  - **Donut/Pie Chart**: proporsi Kepatuhan, Metode, dan Sarung Tangan.
  - **Trend Line + Area Chart**: perkembangan persentase kepatuhan dari waktu ke waktu.
  - Grafik batang horizontal per WHO Moment & per Profesi.
- **Laporan Excel (`.xlsx`)**
  - 5 lembar kerja terformat: *Ringkasan*, *Detail Observasi*, *Rekap Tenaga Kesehatan*, *Rekap Five Moments*, dan *Metode dan Sarung Tangan*.
  - Menggunakan kalkulasi domain yang sama persis dengan Dashboard (`ComplianceCalculator`).
  - Validasi struktur arsip ZIP/XML sebelum status sukses ditampilkan; simpan via SAF & *share sheet*.
- **Cadangan & Pemulihan Data (Pengaturan)**
  - Ekspor & pulihkan penuh database lokal ke file **`.json`** dengan verifikasi checksum **SHA-256**.
  - Pemulihan bersifat *non-destructive merge* (aman, tidak menghapus data yang tidak ada di backup).
  - Menampilkan **Status Kesehatan Database** (jumlah tenaga kesehatan, observasi aktif, dan status WAL).

---

## Teknologi & Dependensi

Versi sesuai [`gradle/libs.versions.toml`](gradle/libs.versions.toml):

| Kategori | Library / Tool | Versi |
|---|---|---|
| **Bahasa** | Kotlin | `2.0.21` |
| **Build Tool** | Android Gradle Plugin (AGP) | `8.7.3` |
| **Build System** | Gradle Wrapper | `8.10.2` |
| **Compiler Plugin** | KSP | `2.0.21-1.0.28` |
| **JDK (build)** | Java / Temurin JDK | `17` |
| **UI Framework** | Jetpack Compose BOM (Material 3, UI, Icons Extended) | `2024.12.01` |
| **Core & Activity** | `androidx.core:core-ktx` / `activity-compose` | `1.15.0` / `1.9.3` |
| **Lifecycle & ViewModel** | `androidx.lifecycle:*` | `2.8.7` |
| **Navigasi** | `androidx.navigation:navigation-compose` | `2.8.5` |
| **Async / Reactive** | `kotlinx-coroutines-core` / `android` | `1.9.0` |
| **Database Lokal** | Room (`runtime`, `ktx`, `compiler`, WAL mode) | `2.6.1` |
| **Preferensi Lokal** | `androidx.datastore:datastore-preferences` | `1.1.1` |
| **Date / Time** | `java.time` (bawaan Android API 26+) | Bawaan platform |
| **Ekspor Excel (`.xlsx`)** | Writer OOXML SpreadsheetML murni Kotlin | *0 dependensi tambahan* |
| **Pie & Trend Chart** | Jetpack Compose `Canvas` kustom | *0 dependensi tambahan* |
| **Backup JSON + SHA-256** | Codec JSON murni Kotlin + `java.security.MessageDigest` | *0 dependensi tambahan* |
| **Testing** | JUnit `4.13.2`, Coroutines Test `1.9.0`, Room Testing `2.6.1`, Espresso `3.6.1`, Compose UI Test | — |

---

## Keamanan, Privasi & Availability (CIA Triad)

- **Confidentiality & Privacy:** Tidak ada izin `INTERNET`, tidak ada server/cloud, tidak ada analitik/telemetri, dan tidak ada data identitas pasien (nama/No. RM/diagnosis).
- **Integrity:**
  - Validasi ketat di layer domain + transaksi atomik Room (`withTransaction`).
  - Enum disimpan sebagai kode string stabil (bukan *ordinal*).
  - Skema Room diekspor & diversi (`app/schemas/.../1.json`, `2.json`) — **tanpa *destructive migration***.
  - File backup JSON diverifikasi dengan **SHA-256 checksum** sebelum dipulihkan.
  - File Excel diverifikasi kelengkapan ZIP/XML sebelum status sukses muncul.
- **Availability:**
  - Mode **SQLite WAL (`WRITE_AHEAD_LOGGING`)** aktif untuk ketahanan terhadap crash/mati daya.
  - Dialog konfirmasi rekapitulasi sebelum simpan & *soft-delete* + Undo.
  - Backup & restore JSON manual untuk perlindungan terhadap kehilangan/kerusakan perangkat.

---

## Riwayat Versi (Changelog)

### `v1.1.0` (`versionCode: 2`) — 2026-12-23
- Menambahkan **Pie/Donut Chart** (Kepatuhan, Metode, Sarung Tangan) dan **Trend Line + Area Chart** di Dashboard.
- Menambahkan live **autocomplete dropdown** saat mengetik nama tenaga kesehatan (mis. `dr n` → `dr. Nurhadi`) tanpa mencemari tabel alias.
- Mengubah input WHO Five Moments menjadi **multi-select checklist** (`Pilih semua` / `Hapus semua`) dalam 1 transaksi atomik (`batch_id`).
- Mengubah label metode tidak dilakukan menjadi **`[Tidak ada]`** dengan aturan: ≥1 momen dicentang wajib pilih metode; 0 momen dicentang boleh kosong / `[Tidak ada]`.
- Menambahkan **Dialog Konfirmasi Rekapitulasi** sebelum menyimpan observasi.
- Mengaktifkan **SQLite WAL mode**, migrasi non-destruktif **v1 → v2**, dan fitur **Backup & Restore JSON (SHA-256)** di Pengaturan.
- Hasil test: **27/27 unit test lulus**.

### `v1.0.0` (`versionCode: 1`) — 2026-12-22
- Rilis awal offline-first: Dashboard, Observasi WHO Five Moments, Manajemen Tenaga Kesehatan, Riwayat Harian, Ekspor Excel 5 sheet (`.xlsx`), dan Pengaturan.
- Hasil test: **21/21 unit test lulus**.

---

## Cara Build & Jalankan Test (Untuk Developer)

Prasyarat:
- **JDK 17**
- **Android SDK** (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`)
- File `local.properties` berisi `sdk.dir=<path-ke-android-sdk>`

Perintah (Windows PowerShell):

```powershell
# Jalankan unit test dan bangun APK debug
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Output build Gradle mentah:
- `app/build/outputs/apk/debug/app-debug.apk`
- Skema database Room: `app/schemas/id.handhygiene.monitor.data.local.database.AppDatabase/`

---

## Catatan Validasi Klinis

Sebelum dipakai di lingkungan produksi rumah sakit, tim **PPI** perlu memvalidasi:
- Definisi operasional WHO Five Moments.
- Rumus kepatuhan & penyebut persentase metode/sarung tangan.
- Format resmi laporan Excel rumah sakit.

Dokumentasi teknis & keputusan desain lengkap ada di folder [`docs/`](docs/) dan [`docs/07-DECISIONS-AND-OPEN-QUESTIONS.md`](docs/07-DECISIONS-AND-OPEN-QUESTIONS.md).

## Lisensi

Lihat file [`LICENSE`](LICENSE).
