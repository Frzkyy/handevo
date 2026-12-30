<p align="center">
  <img src="docs/assets/handevo-logo.png" alt="Handevo Logo" width="220" />
</p>

<h1 align="center">Handevo</h1>

<p align="center">
  Aplikasi Android <strong>offline-first</strong> untuk evaluasi dan pemantauan kepatuhan kebersihan tangan (<em>hand hygiene</em>) tenaga kesehatan, lengkap dengan visualisasi grafik dan ekspor laporan Excel (<code>.xlsx</code>).
</p>

<p align="center">
  <strong>Versi:</strong> 2.6.0 &nbsp;|&nbsp;
  <strong>Platform:</strong> Android 8.0+ (API 26–35) &nbsp;|&nbsp;
  <strong>Mode:</strong> 100% Offline
</p>

<p align="center">
  <a href="https://github.com/Frzkyy/handevo/releases/download/v2.6.0/Handevo-v2.6.0.apk">
    <img src="https://img.shields.io/badge/Download_APK-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Download APK untuk Android" height="48" />
  </a>
</p>

---

## Unduh APK

| Atribut | Detail |
|---|---|
| **Unduh Langsung** | [`Handevo-v2.6.0.apk`](https://github.com/Frzkyy/handevo/releases/download/v2.6.0/Handevo-v2.6.0.apk) |
| **Halaman Rilis** | [GitHub Releases `v2.6.0`](https://github.com/Frzkyy/handevo/releases/tag/v2.6.0) |
| **Versi** | `2.6.0` (`versionCode: 12`) |
| **Ukuran File** | `18.29 MB` (`19,176,227` bytes) |
| **Package ID** | `id.handhygiene.monitor` |
| **SHA-256** | `7CC277CA94BC7B492A4CE39793DDC39CD2C4D345D5E44257498AF80C2E541C43` |

### Cara Install di Android
1. Unduh file [`Handevo-v2.6.0.apk`](https://github.com/Frzkyy/handevo/releases/download/v2.6.0/Handevo-v2.6.0.apk) ke perangkat Android.
2. Buka **File Manager** → temukan file `Handevo-v2.6.0.apk` → ketuk untuk menginstal.
3. Jika diminta izin **Instal aplikasi tidak dikenal**, aktifkan lalu lanjutkan instalasi.
4. Jika memperbarui dari versi sebelumnya (`1.x` / `2.x`), data lama tetap tersimpan aman (migrasi database non-destruktif; observasi lama tanpa ruangan tampil sebagai `"Belum diisi"`).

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
  - Filter periode (*Hari ini*, *Minggu ini*, *Bulan ini*, *Tahun ini*, *Semua waktu*, *Rentang khusus*) dan **filter ruangan (`Semua` + setiap ruangan yang tercatat)**.
  - Saat **`Semua`** dipilih, tampil ringkasan **Kepatuhan per Ruangan** (`X/Y patuh`).
  - Tampilan berdampingan **`Diagram Batang | Trend`** (**Vertical Bar Chart | Trend Line Chart**) untuk:
    1. Kepatuhan total semua profesi (`Patuh` vs `Tidak`).
    2. Kepatuhan 5 Momen Kebersihan Tangan WHO (`M1`–`M5`, format ringkas `X/Y patuh`).
    3. Analisis interaktif per profesi (`Dokter`, `Perawat`, `Profesi Lainnya` beserta rincian jenis profesi di dalamnya).
  - Tombol **`(i)` Tentang Aplikasi** menampilkan logo Handevo, nama aplikasi, versi saat ini, dan pembuat.
- **Catat Observasi (5 Langkah)**
  1. Pilih **Profesi** (`Dokter`, `Perawat`, atau `Profesi Lainnya`). Jika memilih `Profesi Lainnya`, **jenis profesi wajib diisi** (mis. `Apoteker`, `CS`, `Labor`). Jenis profesi dari observasi yang sudah difinalisasi dapat dipilih cepat.
  2. Isi **Ruangan** (ketik bebas atau pilih cepat dari ruangan yang pernah dipakai). Boleh kosong saat **`Simpan Sementara`**, **wajib diisi saat `Finalisasi`**.
  3. Isi **Nama orang** (opsional) dengan saran otomatis saat mengetik, tombol **`Pilih dari orang yang sudah ada`**, atau **`Lewati nama`**.
  4. Isi **Kebersihan Tangan (5 Momen WHO)** per poin:
     - **M1** (*Sebelum kontak dengan pasien*): `Handwash` / `Handrub` / `Tidak`
     - **M2** (*Sebelum melakukan tindakan aseptik*): `Handwash` / `Handrub` / `Tidak`
     - **M3** (*Setelah kontak dengan cairan tubuh pasien*): `Handwash` / `Handrub` / `Tidak` **+ wajib** `Sarung tangan` / `Tidak`
     - **M4** (*Setelah kontak dengan pasien*): `Handwash` / `Handrub` / `Tidak`
     - **M5** (*Setelah kontak dengan lingkungan pasien*): `Handwash` / `Handrub` / `Tidak`
     - Tombol **`Batal`** di tiap momen mengosongkan pilihan momen tersebut saja (di M3 termasuk sarung tangan).
  5. Tambahkan **Catatan** (opsional, tanpa data pribadi pasien).
  - **`Simpan Sementara` (tombol besar):** menyimpan progres sebagian ke tab **Riwayat** (tanpa auto-save) untuk diedit lagi nanti; **belum dihitung** di Beranda maupun Laporan.
  - **`Finalisasi` (tombol kecil):** memvalidasi ruangan + seluruh 5 momen (+ sarung tangan M3 & jenis `Profesi Lainnya`), menampilkan dialog konfirmasi beserta **checkbox peringatan wajib dicentang**, lalu mengunci data secara permanen.
  - **Aturan Kepatuhan:** suatu momen dinilai **Patuh** jika tidak memilih `Tidak` (`Handwash` atau `Handrub`), dan khusus **M3** wajib memakai **`Sarung tangan`**. Evaluasi keseluruhan dinyatakan **Patuh** jika seluruh `5/5` momen patuh.
- **Manajemen Tenaga Kesehatan (`Tenkes`)**
  - Tambah, ubah, cari, filter profesi (`Dokter`, `Perawat`, `Profesi Lainnya` dengan keterangan wajib), nonaktifkan, dan aktifkan kembali tenaga kesehatan tanpa menghapus riwayat observasi.
- **Riwayat Harian**
  - Navigasi antar tanggal dengan pemilih kalender — pergantian hari tidak menghapus data.
  - Catatan **`Simpan Sementara`** ditandai badge peringatan (`SEMENTARA • X/5`), dapat dilanjutkan dengan form yang sama seperti tab **Catat**, atau dihapus.
  - Catatan yang sudah **`Finalisasi`** berstatus **Terkunci** (tidak dapat diubah atau dihapus).
- **Laporan & Ekspor Excel (`.xlsx` Anonim + Grafik Asli Excel + Sheet per Ruangan)**
  - Menampilkan pratinjau metrik ringkas (termasuk jumlah ruangan) di aplikasi tanpa chart di layar Laporan agar ringan & fokus.
  - Mengekspor **1 file Excel** terformat & **anonim** (tanpa nama tenaga kesehatan maupun nama pengamat — hanya profesi/pekerjaan & ruangan):
    1. *Ringkasan* (KPI keseluruhan, 5 Momen, Profesi, rincian `Profesi Lainnya`, dan **Rekapitulasi per Ruangan**).
    2. *Detail Observasi* (anonim + kolom **Ruangan**).
    3. *Rekap Profesi* (anonim, termasuk rincian `Profesi Lainnya`).
    4. *Rekap Five Moments*.
    5. *Metode dan Sarung Tangan*.
    6. *Grafik* (4 chart asli OOXML Excel: *Batang Kepatuhan Total*, *Batang 5 Momen WHO*, *Trend Kepatuhan (%)*, dan ***Kepatuhan per Ruangan***).
    7. *Sheet khusus untuk setiap ruangan* (`R. <nama ruangan>`, nama tab otomatis dirapikan agar valid di Excel) berisi KPI, tabel 5 Momen, Trend, Profesi, Rincian Profesi Lainnya, **serta 2 chart asli Excel** (*Batang 5 Momen* & *Trend Kepatuhan*) khusus ruangan tersebut.
  - Menggunakan aturan kalkulasi yang sama persis dengan Beranda, dengan validasi arsip ZIP/XML sebelum file dinyatakan berhasil disimpan.
- **Pengaturan & Cadangan Data**
  - Identitas laporan opsional (nama rumah sakit, unit/ruangan, nama pengamat) dan zona waktu.
  - **Backup & Restore JSON** dengan checksum **SHA-256** (pemulihan bersifat *merge* non-destruktif) serta indikator status kesehatan database (`WAL` aktif).

---

## Cara Menggunakan Aplikasi

1. Buka tab **Tenkes** untuk menambahkan daftar tenaga kesehatan (opsional — observasi tetap bisa dicatat tanpa nama).
2. Buka tab **Catat**, isi langkah 1–5 (termasuk **Ruangan** sebelum Finalisasi). Tekan **`Simpan Sementara`** bila ingin melanjutkan nanti, atau tekan **`Finalisasi`** bila semua 5 momen sudah lengkap.
3. Bila disimpan sementara, buka tab **Riwayat** untuk melanjutkan/mengubah data hingga siap difinalisasi (centang peringatan konfirmasi untuk mengunci data).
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
| **Penjadwalan Offline** | `androidx.work:work-runtime-ktx` (Cadangan Otomatis Berkala) | `2.10.0` |
| **Date / Time** | `java.time` (bawaan Android API 26+) | Platform |
| **Ekspor Excel (`.xlsx`)** | Writer OOXML SpreadsheetML murni Kotlin | *0 dependensi tambahan* |
| **Chart (Batang & Trend)** | Jetpack Compose `Canvas` kustom | *0 dependensi tambahan* |
| **Backup JSON + SHA-256** | Codec JSON murni Kotlin + `MessageDigest` | *0 dependensi tambahan* |
| **Pengujian** | JUnit `4.13.2`, Coroutines Test `1.9.0`, Room Testing `2.6.1`, Espresso `3.6.1` | — |

---

## Privasi, Keamanan & Keandalan Data

- **Offline & Privat:** Tidak meminta izin `INTERNET`, tanpa server/cloud, tanpa analitik, dan tidak mengumpulkan data identitas pasien.
- **Integritas Data:** Validasi domain ketat, transaksi Room atomik, enum disimpan dengan kode string stabil, migrasi skema eksplisit (`1.json` → `2.json` → `3.json` → `4.json`) tanpa *destructive migration*, dan validasi SHA-256 pada file backup.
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

### `v2.6.0` (`versionCode: 12`)
- **Cadangan Otomatis Berkala (100% Offline):** Menjadwalkan backup otomatis ke `Documents/Handevo/Backups/` (default **1 minggu sekali**, interval dapat diubah 1–365 hari di **Pengaturan**, otomatis menyimpan 8 file terbaru, tetap aman meski aplikasi ter-uninstall).
- **Debug Mode dengan Log Error Detail:** Menampilkan catatan crash & error aplikasi secara rinci lengkap dengan tombol **Salin Log** dan **Hapus Log** (dilindungi password + jeda percobaan).
- **Peningkatan Keandalan Data (CIA & Availability):**
  - Memperbaiki **Restore Backup** agar tidak gagal karena foreign key saat menggabungkan data, mendukung UTF-8 BOM, validasi ketat UUID/enum/konsistensi klinis, ikut mencadangkan pengaturan RS/Unit/Zona Waktu, dan memakai mode penulisan truncate (`wt`) untuk mencegah korup saat menimpa file.
  - Menambahkan proteksi anti-crash `DataStore` (`ReplaceFileCorruptionHandler`), cek kesehatan database nyata (`WAL` & `PRAGMA quick_check`), konfirmasi keluar saat **Edit Simpan Sementara**, serta menonaktifkan backup cloud otomatis Android (`allowBackup="false"`).
- **Perbaikan Laporan Excel & UI:**
  - Memperbaiki XML escaping grafik untuk nama ruangan bersimbol (mis. `IGD & ICU`), menambahkan kolom **Sesi** dan hitung tinggi catatan multi-baris di *Detail Observasi*, merapikan header/border *Ringkasan*, menyeragamkan istilah `Handwash (sabun & air)`, dan merapikan proporsi cetak grafik.
  - Memperbaiki hitungan observasi di tab **Tenkes** & status DB (sebelumnya 5×), filter ruangan nyangkut & tab `"Belum dirinci"` di **Beranda**, deteksi duplikat saat melanjutkan draft, serta tampilan pesan error di seluruh layar.
- Tidak ada perubahan skema database (tetap Room v4). Seluruh **37/37 unit test lulus**.

### `v2.5.0` (`versionCode: 11`)
- **Pilih cepat Profesi Lainnya:** jenis profesi dari observasi yang sudah difinalisasi muncul sebagai tombol pilihan pada tab **Catat**.
- **Batal per momen:** tombol **`Batal`** untuk mengosongkan pilihan satu momen tanpa memengaruhi momen lain.
- Tidak ada perubahan skema database.

### `v2.4.0` (`versionCode: 10`)
- **Pencatatan Ruangan:** Menambahkan langkah **2. Ruangan** pada tab **Catat** (input bebas + pilihan cepat dari ruangan sebelumnya, tidak hardcoded). Boleh kosong saat **`Simpan Sementara`**, wajib diisi saat **`Finalisasi`**, tampil di dialog konfirmasi & kartu/pencarian **Riwayat**.
- **Beranda per Ruangan:** Menambahkan filter chip **`Semua`** + setiap ruangan yang tercatat sehingga KPI, diagram batang/trend, dan tab profesi mengikuti ruangan yang dipilih. Saat **`Semua`** aktif, tampil juga ringkasan **Kepatuhan per Ruangan**.
- **Laporan Excel (1 file, anonim, per ruangan):**
  - Menambahkan tabel **`REKAPITULASI PER RUANGAN`** di *Ringkasan* dan kolom **`Ruangan`** di *Detail Observasi* (tetap anonim).
  - Menambahkan grafik ke-4 (*Kepatuhan per Ruangan*) di sheet *Grafik*.
  - Membuat **sheet khusus untuk setiap ruangan** lengkap dengan KPI, tabel 5 Momen/Profesi/Trend, serta **2 grafik asli Excel** (*Batang 5 Momen* & *Trend Kepatuhan*) khusus ruangan tersebut (nama tab disanitasi sesuai aturan Excel `≤31` karakter).
- **Database & Backup:** Room schema **v4** (`MIGRATION_3_4` non-destruktif, data lama tanpa ruangan tampil sebagai `"Belum diisi"`) dan format backup **v3** (tetap mendukung v1/v2).
- Seluruh **30/30 unit test lulus**.

### `v2.3.0` (`versionCode: 9`)
- Mengganti nama & hierarki tombol tab **Catat**: **`Simpan Sementara`** dibuat besar (utama, aman agar tidak salah tekan) dan **`Finalisasi`** dibuat kecil (sekunder).
- Menambahkan **checkbox peringatan wajib** pada dialog konfirmasi **Finalisasi** — tombol **`Finalisasi & Kunci`** baru aktif setelah user mencentang persetujuan.
- Menghapus chart dari layar **Laporan** di aplikasi dan menambahkan **3 grafik asli Excel (OOXML native charts)** pada sheet ke-6 **`Grafik`** di file `.xlsx`: *Diagram Batang Kepatuhan Total*, *Diagram Batang 5 Momen WHO*, dan *Trend Kepatuhan (%)*.
- Memperbarui penamaan status di tab **Riwayat** (*Simpan Sementara* / *Sudah Difinalisasi*).
- Seluruh **28/28 unit test lulus** (termasuk validasi XML 6 sheet dan 3 file chart Excel).

### `v2.2.0` (`versionCode: 8`)
- Menambahkan alur **Draft / Commit** dengan tabel terpisah `draft_evaluations` (Room schema v3, migrasi non-destruktif `2 → 3`): draft tidak dihitung di Beranda/Laporan, dapat dilanjutkan dari Riwayat, dan data yang sudah difinalisasi bersifat terkunci.
- Menjadikan laporan Excel **anonim** (menghapus nama tenaga kesehatan & nama pengamat; Sheet 3 menjadi `Rekap Profesi`).
- Menambahkan tombol kecil **`Debug mode`** berpassword di bagian bawah **Pengaturan** untuk reset seluruh data lokal.

### `v2.1.0` (`versionCode: 7`)
- **Beranda:** Menghapus chart *Handrub/Sabun* dan *Sarung Tangan*, serta mengganti seluruh diagram pie menjadi **Diagram Batang vertikal** (label variabel di bawah tiap batang) berdampingan dengan **Trend Chart**.
- **Profesi:** Menghapus **Mahasiswa** dari pilihan aktif (data lama tetap aman dibaca). Mengubah keterangan **Profesi Lainnya** menjadi **wajib diisi** (mis. `Apoteker`, `CS`, `Labor`) dengan rincian persentase otomatis di **Laporan** dan **Excel Sheet 1 (`Ringkasan`)**.
- **Form Catat Observasi:** Pilihan **per momen WHO** — M1, M2, M4, M5 (`Handwash` / `Handrub` / `Tidak`) dan **M3** (*Setelah kontak dengan cairan tubuh pasien*) (`Handwash` / `Handrub` / `Tidak` **+ wajib** `Sarung tangan` / `Tidak`). Patuh = tidak memilih `Tidak` dan khusus M3 wajib memakai sarung tangan.
- **Tab Laporan:** Menambahkan **Diagram Batang & Trend Chart** yang sama seperti Beranda beserta rincian **Profesi Lainnya**.
- Seluruh **28/28 unit test lulus**.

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
