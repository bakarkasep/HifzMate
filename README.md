# HifzMate

Aplikasi Android pendamping hafalan Al-Qur'an dan muraja'ah: buat target hafalan, dapatkan jadwal sesi yang mengikuti waktu salat atau jam pilihanmu, laporkan hasilnya, lalu pantau progresnya.

Gratis, tanpa iklan, tanpa pembelian dalam aplikasi.

> **Status:** versi 1.0 sedang ditinjau Google Play (30 Desember 2026). Lihat juga [status dataset](#status-dataset-al-quran).

## Fitur

**Target hafalan**
- Pilih rentang berdasarkan surah dan ayat, atau juz.
- Tentukan tenggat dan kapasitas kata per sesi. Ayat tidak dipotong di tengah.
- Catatan realisme ditampilkan sebelum target disimpan.

**Jadwal dan pengingat**
- Sesi berbasis waktu salat atau jam bebas, maksimal 7 jadwal aktif.
- Waktu salat dihitung di perangkat dengan parameter Kemenag (Subuh 20°, Isya 18°, ihtiyath 2 menit) dan Ashar menurut mazhab Syafi'i.
- Lokasi bisa dari GPS atau diisi manual.
- Notifikasi pengingat dengan bunyi khusus, dijadwalkan ulang setelah perangkat dinyalakan ulang atau zona waktu berubah.

**Laporan dan progres**
- Lapor hasil sesi: hafal semua, sebagian, atau belum.
- Riwayat progres, dengan koreksi laporan.
- Statistik ayat dikuasai dan sisa target.

**Muraja'ah**
- Terpisah dari hafalan baru.
- Jeda ulang 1, 3, 7, 14, 30, 60, atau 90 hari, boleh lebih dari satu.

**Lainnya**
- Tema mengikuti sistem, terang, atau gelap.
- Tutorial penggunaan.
- Lisensi pihak ketiga bisa dibaca di layar Tentang.

## Privasi

- Data hafalan disimpan di perangkat.
- Aplikasi tidak memiliki akun, iklan, atau SDK pelacakan, dan manifest-nya tidak meminta izin internet.
- Nama kota diambil lewat `Geocoder` bawaan Android jika tersedia, yang dapat memakai layanan jaringan milik sistem.
- Backup Android diaktifkan (`allowBackup`), sehingga data aplikasi dapat ikut dicadangkan oleh sistem sesuai pengaturan perangkat.

| Izin | Kegunaan |
|---|---|
| `POST_NOTIFICATIONS` | Menampilkan pengingat (Android 13+) |
| `SCHEDULE_EXACT_ALARM` | Pengingat tepat waktu (Android 12+) |
| `RECEIVE_BOOT_COMPLETED` | Menjadwalkan ulang setelah perangkat menyala |
| `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` | Menghitung waktu salat |

## Teknologi

| Bagian | Yang dipakai |
|---|---|
| Bahasa | Kotlin |
| UI | XML, ViewBinding, Material Components, Navigation |
| Database | Room (database Al-Qur'an dan database pengguna terpisah) |
| Latar belakang | AlarmManager, WorkManager, Coroutines |
| Build | Gradle 9.6.0, Android Gradle Plugin 9.4.1, KSP |
| Android | minSdk 24 (Android 7.0), targetSdk dan compileSdk 37 |

`applicationId` adalah `app.project.hifzmate`, sedangkan namespace kode adalah `lat.palm.hifzmate`.

## Struktur proyek

```
app/src/main/java/lat/palm/hifzmate/
├── ui/           layar (Fragment dan ViewModel)
├── domain/       model, logika, use case, kontrak repository
├── data/         Room, repository, lokasi, waktu
└── background/   alarm, notifikasi, worker

dataset-source/   sumber teks dan metadata Al-Qur'an serta manifest
tools/            skrip konversi dan pembuatan database
licenses/         teks lisensi font
docs/             dokumentasi dataset
```

## Menjalankan proyek

Kebutuhan: Android Studio yang mendukung AGP 9.4, dan Android SDK 37.

```bash
git clone https://github.com/bakarkasep/HifzMate.git
cd HifzMate
./gradlew assembleDebug
```

Di Windows PowerShell, gunakan `.\gradlew`.

### Pengujian

```bash
./gradlew testDebugUnitTest            # unit test
./gradlew connectedDebugAndroidTest    # butuh perangkat atau emulator
```

### Build rilis

Buat `keystore.properties` di root proyek:

```properties
storeFile=/path/ke/keystore.jks
storePassword=...
keyAlias=...
keyPassword=...
```

```bash
./gradlew bundleRelease    # .aab untuk Play Store
./gradlew assembleRelease  # .apk
```

`keystore.properties` dan file keystore sudah masuk `.gitignore`. **Jangan pernah di-commit.** Tanpa file tersebut, hasil build rilis tidak ditandatangani.

## Status dataset Al-Qur'an

Database berisi 114 surah dan 6.236 ayat, dibuat dari Tanzil Quran Text (Uthmani 1.1) dan Tanzil Quran Metadata 1.0.

Manifest dataset masih berstatus **`NOT_RELEASE_READY`**, karena:

- keaslian berkas teks belum dicocokkan dengan checksum dari penerbit;
- batas juz dan halaman belum diverifikasi dengan referensi yang independen.

Pemeriksaan kelengkapan dan format sudah lulus, tetapi itu bukan pengganti dua verifikasi di atas. Rinciannya ada di [`LAPORAN_VERIFIKASI_DATASET.md`](LAPORAN_VERIFIKASI_DATASET.md) dan [`dataset-source/`](dataset-source/).

Jika menemukan kesalahan pada teks atau pemetaan ayat, mohon laporkan lewat [Issues](https://github.com/bakarkasep/HifzMate/issues).

## Atribusi dan lisensi

- Teks dan metadata Al-Qur'an: [Tanzil Project](https://tanzil.net). Teksnya tidak boleh diubah.
- Font: Amiri dan Plus Jakarta Sans (SIL Open Font License 1.1).
- Efek suara: Foximusic AI SFX Generator dan ElevenLabs.

Rincian lengkap ada di [`NOTICE`](NOTICE).

Lisensi untuk kode HifzMate **belum ditetapkan**.
