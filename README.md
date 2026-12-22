<p align="center">
  <img src="docs/assets/handevo-logo.png" alt="Handevo Logo" width="220" />
</p>

<h1 align="center">Handevo</h1>

<p align="center">
  Aplikasi Android <strong>offline-first</strong> untuk evaluasi dan pemantauan kepatuhan kebersihan tangan (<em>hand hygiene</em>) tenaga kesehatan, lengkap dengan visualisasi grafik dan ekspor laporan Excel (<code>.xlsx</code>).
</p>

<p align="center">
  <strong>Versi:</strong> 2.0.0 &nbsp;|&nbsp;
  <strong>Platform:</strong> Android 8.0+ (API 26–35) &nbsp;|&nbsp;
  <strong>Mode:</strong> 100% Offline &nbsp;|&nbsp;
  <strong>Oleh:</strong> Said Fairuz Zacky
</p>

<p align="center">
  <a href="https://github.com/Frzkyy/handevo/raw/main/releases/Handevo-v2.0.0.apk">
    <img src="https://img.shields.io/badge/Download_APK-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Download APK untuk Android" height="48" />
  </a>
</p>

---

## Unduh APK

| Atribut | Detail |
|---|---|
| **File APK** | [`releases/Handevo-v2.0.0.apk`](releases/Handevo-v2.0.0.apk) |
| **Versi** | `2.0.0` (`versionCode: 6`) |
| **Ukuran File** | `17.91 MB` (`18,777,598` bytes) |
| **Package ID** | `id.handhygiene.monitor` |
| **SHA-256** | `F6242F113B9D555BDECDDF97F8C4CDBA6EA64539DC536C9AE9C9C12EF980F2C2` |

### Cara Install di Android
1. Unduh file [`Handevo-v2.0.0.apk`](releases/Handevo-v2.0.0.apk) ke perangkat Android.
2. Buka **File Manager** → temukan file `Handevo-v2.0.0.apk` → ketuk untuk menginstal.
3. Jika diminta izin **Instal aplikasi tidak dikenal**, aktifkan lalu lanjutkan instalasi.
4. Jika memperbarui dari versi sebelumnya (`1.x`), data lama tetap tersimpan aman (migrasi database non-destruktif).

---

## Kebutuhan Sistem

| Kebutuhan | Spesifikasi |
|---|---|
| **Android Minimum** | Android 8.0 Oreo (**API 26**) |
| **Target / Compile SDK** | Android 15 (**API 35**) |
| **Koneksi Internet** | Tidak diperlukan (tanpa izin `INTERNET`) |
| **Akun / Login** | Tidak diperlukan |
| **Ruang Penyimpanan** | ± 50 MB (disarankan lebih untuk cadangan data & laporan Excel) |
| **Zona Waktu Default** | `Asia/Jakarta` (WIB) — dapat diubah ke WITA, WIT, atau UTC di **Pengaturan** |

---

## Fitur Utama

- **Beranda (Ringkasan & Grafik)**
  - Kartu KPI: **Total Tenkes**, **Tingkat Kepatuhan**, **Patuh**, dan **Tidak Patuh**.
  - Filter periode: *Hari ini*, *Minggu ini*, *Bulan ini*, *Tahun ini*, *Semua waktu*, dan *Rentang khusus*.
  - Tampilan berdampingan **`Proporsi | Trend`** (**Pie Chart | Trend Line Chart**) untuk:
    1. Total kepatuhan semua profesi.
    2. 5 Momen Kebersihan Tangan WHO (dengan format ringkas `X/Y patuh`).
    3. Distribusi metode (`Handrub`, `Sabun dan air`, `Tidak ada`).
    4. Distribusi penggunaan sarung tangan (`Ya`, `Tidak`, `Tidak Berlaku`).
    5. Analisis interaktif per profesi (`Dokter`, `Perawat`, `Mahasiswa`, `Profesi Lainnya`).
  - Tombol **`(i)` Tentang Aplikasi** menampilkan logo Handevo, nama aplikasi, versi saat ini, dan pembuat.
- **Catat Observasi (6 Langkah)**
  1. Pilih **Profesi** (wajib).
  2. Isi **Nama orang** (opsional) dengan saran otomatis saat mengetik, tombol **`Pilih dari orang yang sudah ada`**, atau **`Lewati nama`**.
  3. Centang **5 Momen WHO** (multi-pilih, tersedia tombol **`Pilih semua`** dan **`Hapus semua`**).
  4. Pilih **Metode** (`Handrub (alkohol)`, `Sabun dan air`, atau `[Tidak ada]`). Jika ≥ 1 momen dicentang, metode wajib diisi; jika 0 momen dicentang, metode boleh kosong / `[Tidak ada]`.
  5. Pilih status **Sarung tangan** (`Ya`, `Tidak`, `Tidak Berlaku`).
  6. Tambahkan **Catatan** (opsional, tanpa data pribadi pasien).
  - Sebelum disimpan, muncul **Dialog Konfirmasi Rekapitulasi** untuk mencegah salah tekan.
  - Aturan evaluasi kepatuhan: **Patuh hanya jika `5/5` Momen WHO dilakukan**; selain itu (`0/5`–`4/5`), termasuk meski memakai hand sanitizer atau sarung tangan, dihitung **Tidak Patuh**.
- **Manajemen Tenaga Kesehatan (`Tenkes`)**
  - Tambah, ubah, cari, filter profesi, nonaktifkan, dan aktifkan kembali tenaga kesehatan tanpa menghapus riwayat observasi.
- **Riwayat Harian**
  - Navigasi antar tanggal dengan pemilih kalender — pergantian hari tidak menghapus data.
  - Edit observasi tanpa duplikasi & hapus aman dengan konfirmasi + **Urungkan (Undo)**.
- **Laporan Excel (`.xlsx`)**
  - Mengekspor 5 lembar kerja terformat: *Ringkasan*, *Detail Observasi*, *Rekap Tenaga Kesehatan*, *Rekap Five Moments*, dan *Metode dan Sarung Tangan*.
  - Menggunakan aturan kalkulasi yang sama persis dengan Beranda, dengan validasi arsip sebelum file dinyatakan berhasil disimpan.
- **Pengaturan & Cadangan Data**
  - Identitas laporan opsional (nama rumah sakit, unit/ruangan, nama pengamat) dan zona waktu.
  - **Backup & Restore JSON** dengan checksum **SHA-256** (pemulihan bersifat *merge* non-destruktif) serta indikator status kesehatan database (`WAL` aktif).

---

## Cara Menggunakan Aplikasi

1. Buka tab **Tenkes** untuk menambahkan daftar tenaga kesehatan (opsional — observasi tetap bisa dicatat tanpa nama).
2. Buka tab **Catat**, lengkapi langkah 1–6, lalu ketuk **Tinjau & Simpan Observasi**.
3. Periksa ulang ringkasan di dialog konfirmasi, lalu ketuk **Konfirmasi & Simpan**.
4. Pantau hasil dan tren kepatuhan di tab **Beranda** (pilih filter periode atau tab profesi sesuai kebutuhan).
5. Tinjau, ubah, atau hapus catatan per tanggal melalui tab **Riwayat**.
6. Ekspor laporan **`.xlsx`** melalui tab **Laporan** untuk disimpan atau dibagikan.
7. Simpan cadangan database berkala lewat ikon **Pengaturan** → **Simpan Cadangan (.json)**.

---

## Tech Stack & Dependensi

Versi dependensi mengacu pada [`gradle/libs.versions.toml`](gradle/libs.versions.toml):

| Kategori | Teknologi / Library | Versi |
|---|---|---|
| **Bahasa** | Kotlin | `2.0.21` |
| **Build Tool** | Android Gradle Plugin (AGP) | `8.7.3` |
| **Build System** | Gradle Wrapper | `8.10.2` |
| **Compiler Plugin** | KSP | `2.0.21-1.0.28` |
| **JDK** | Java (Temurin JDK) | `17` |
| **UI** | Jetpack Compose BOM (Material 3, UI, Icons Extended) | `2024.12.01` |
| **Core & Activity** | `androidx.core:core-ktx` / `activity-compose` | `1.15.0` / `1.9.3` |
| **Lifecycle & ViewModel** | `androidx.lifecycle:*` | `2.8.7` |
| **Navigasi** | `androidx.navigation:navigation-compose` | `2.8.5` |
| **Async / Reactive** | `kotlinx-coroutines-core` / `android` | `1.9.0` |
| **Database Lokal** | Room (`runtime`, `ktx`, `compiler`, mode WAL) | `2.6.1` |
| **Preferensi Lokal** | `androidx.datastore:datastore-preferences` | `1.1.1` |
| **Date / Time** | `java.time` (bawaan Android API 26+) | Platform |
| **Ekspor Excel (`.xlsx`)** | Writer OOXML SpreadsheetML murni Kotlin | *0 dependensi tambahan* |
| **Chart (Pie & Trend)** | Jetpack Compose `Canvas` kustom | *0 dependensi tambahan* |
| **Backup JSON + SHA-256** | Codec JSON murni Kotlin + `MessageDigest` | *0 dependensi tambahan* |
| **Pengujian** | JUnit `4.13.2`, Coroutines Test `1.9.0`, Room Testing `2.6.1`, Espresso `3.6.1` | — |

---

## Privasi, Keamanan & Keandalan Data

- **Offline & Privat:** Tidak meminta izin `INTERNET`, tanpa server/cloud, tanpa analitik, dan tidak mengumpulkan data identitas pasien.
- **Integritas Data:** Validasi domain ketat, transaksi Room atomik, enum disimpan dengan kode string stabil, migrasi skema eksplisit (`1.json` → `2.json`) tanpa *destructive migration*, dan validasi SHA-256 pada file backup.
- **Ketersediaan Data:** SQLite mode **WAL (`WRITE_AHEAD_LOGGING`)**, dialog konfirmasi sebelum simpan, *soft-delete* dengan Undo, dan fitur backup/restore lokal.

---

## Cara Build & Menjalankan Test (Dari Source Code)

Prasyarat:
- **JDK 17**
- **Android SDK** (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`)
- File `local.properties` di root proyek berisi `sdk.dir=<lokasi-android-sdk>`

```powershell
# Menjalankan seluruh unit test dan membangun APK debug
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Output build:
- APK: `app/build/outputs/apk/debug/app-debug.apk`
- Skema Room: `app/schemas/id.handhygiene.monitor.data.local.database.AppDatabase/`

---

## Riwayat Versi

### `v2.0.0` (`versionCode: 6`)
- Logo resmi **Handevo** dipasang sebagai icon aplikasi (adaptive icon & mipmap `mdpi`–`xxxhdpi`), header Beranda, dan dialog About.
- Label KPI Beranda diperbarui dari *Total Peluang* menjadi **`Total Tenkes`**.
- Nama aplikasi diperbarui menjadi **Handevo** dengan info About: nama aplikasi, versi, dan pembuat (**Said Fairuz Zacky**).
- Perhitungan multi-momen dikelompokkan per sesi evaluasi (`batch_id`) sehingga 1 orang = 1 evaluasi (tanpa kelipatan ×5).
- Aturan kepatuhan ketat: **Patuh hanya jika `5/5` Momen WHO dilakukan**; selain itu (`0/5`–`4/5`) dihitung **Tidak Patuh**.
- Seluruh **29/29 unit test lulus**.

### `v1.3.0` (`versionCode: 4`)
- Kartu berdampingan **`Proporsi | Trend`** (Pie Chart & Trend Line Chart) dan analisis interaktif per profesi.
- Format ringkas `X/Y patuh`.

### `v1.2.0` (`versionCode: 3`)
- Perbaikan tata letak header Momen WHO & label navigasi bawah (**Beranda, Catat, Tenkes, Riwayat, Laporan**).
- Langkah form observasi disederhanakan menjadi 1–6, ditambah tombol **`Pilih dari orang yang sudah ada`** dan tombol **`(i)` About**.

### `v1.1.0` (`versionCode: 2`)
- Live autocomplete nama tenaga kesehatan, multi-select 5 Momen WHO, opsi metode `[Tidak ada]`, dialog konfirmasi rekapitulasi, mode SQLite WAL, migrasi v1 → v2, dan backup/restore JSON (SHA-256).

### `v1.0.0` (`versionCode: 1`)
- Rilis awal offline-first: Beranda, Observasi WHO Five Moments, Manajemen Tenaga Kesehatan, Riwayat Harian, Ekspor Excel 5 sheet, dan Pengaturan.

---

## Lisensi

Proyek ini dirilis di bawah lisensi pada file [`LICENSE`](LICENSE).
