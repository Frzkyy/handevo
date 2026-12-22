# Hand Hygiene Monitor

Aplikasi Android **offline-first** untuk mencatat, meninjau, menganalisis, dan mengekspor laporan observasi kebersihan tangan (*hand hygiene*) tenaga kesehatan di rumah sakit dalam format Excel (`.xlsx`).

## Ringkasan Fitur

- **100% Offline & Privat**: Tanpa izin `INTERNET`, tanpa akun/cloud, tanpa analitik, dan tanpa pengumpulan identitas pasien.
- **Observasi Cepat (WHO Five Moments)**: Profesi wajib (`Dokter`, `Perawat`, `Mahasiswa`, `Profesi Lainnya`), nama orang **opsional** dengan alur *"Lewati nama"*, validasi metode/sarung tangan, catatan opsional, anti *double-submit*, serta reset aman setelah simpan.
- **Pencocokan Nama Aman**: Normalisasi NFKC + penghapusan gelar khusus profesi (`dr.`, `dokter`, `drg.`), pencarian *alias* yang telah dikonfirmasi, dan saran *fuzzy* (*"Mungkin orang yang sama?"*) yang **selalu meminta konfirmasi manusia** — tidak pernah menggabungkan identitas secara otomatis.
- **Manajemen Tenaga Kesehatan**: Daftar dinamis (tambah, ubah, cari, filter profesi, nonaktifkan/aktifkan kembali) tanpa menghapus riwayat observasi.
- **Riwayat Harian**: Navigasi tanggal (sebelumnya/berikutnya/pemilih tanggal), otomatis menyesuaikan pergantian hari saat *resume*, edit tanpa duplikasi, serta hapus dengan konfirmasi + *soft-delete/undo*.
- **Ringkasan (Dashboard)**: Filter periode (*Hari ini, Minggu ini, Bulan ini, Tahun ini, Semua waktu, Rentang khusus*), metrik kepatuhan keseluruhan, per WHO Moment, per profesi, distribusi metode & sarung tangan (penyebut eksplisit), serta tren kepatuhan.
- **Ekspor Excel (`.xlsx`)**: Writer OOXML murni Kotlin (tanpa dependensi berat), menghasilkan 5 lembar kerja (*Ringkasan, Detail Observasi, Rekap Tenaga Kesehatan, Rekap Five Moments, Metode dan Sarung Tangan*), memakai kalkulasi domain yang sama persis dengan Dashboard (`ComplianceCalculator`), validasi arsip sebelum status sukses, simpan via Storage Access Framework (SAF), dan *share sheet*.
- **Pengaturan**: Identitas laporan opsional (nama RS, unit/ruangan, nama pengamat) dan zona waktu pemantauan (default `Asia/Jakarta`).

## Stack Teknis

- Kotlin + Jetpack Compose + Material 3 (bahasa Indonesia, tipografi ramah pengguna senior ≥16sp, target sentuh ≥48dp)
- MVVM + Repository + `AppContainer` (DI manual ringan)
- Room / SQLite (`exportSchema = true`, tanpa *destructive migration*)
- DataStore Preferences (pengaturan lokal)
- `java.time` (`minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`)
- Pure-Kotlin `.xlsx` writer (`ZipOutputStream` + OOXML SpreadsheetML)

## Cara Build & Test

Prasyarat: JDK 17 dan Android SDK (`platforms;android-35`, `build-tools;35.0.0`).

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Hasil build APK debug: `app/build/outputs/apk/debug/app-debug.apk`.
Skema Room terekspor di: `app/schemas/id.handhygiene.monitor.data.local.database.AppDatabase/1.json`.

## Validasi Klinis

Sebelum digunakan di lingkungan produksi rumah sakit, tim PPI perlu memvalidasi definisi operasional WHO Five Moments, rumus kepatuhan/penyebut, dan format laporan resmi. Lihat dokumentasi lengkap di folder `docs/` dan keputusan yang tercatat di `docs/07-DECISIONS-AND-OPEN-QUESTIONS.md`.
