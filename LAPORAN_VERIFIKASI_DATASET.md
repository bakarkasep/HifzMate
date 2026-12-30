# LAPORAN VERIFIKASI DATASET QURAN — HIFZMATE

Tanggal pembaruan: 30 Desember 2026  
Proyek: HifzMate  
Package: `lat.palm.hifzmate`  
Status keseluruhan: **NOT RELEASE READY**

---

## 1. Ringkasan

Verifikasi dataset Al-Qur'an HifzMate telah mencakup pemeriksaan struktur teks, metadata surah dan ayat, pemetaan Juz, pemetaan halaman, serta perbandingan eksternal terhadap metadata tata letak Mushaf.

Hasil penting:
- Teks Tanzil lokal identik secara byte dengan berkas pembanding yang diunduh langsung dari Tanzil.
- Dataset memiliki 6.236 ayat dan 604 halaman.
- Batas Juz telah diperiksa konsistensi internalnya.
- Pemetaan halaman Tanzil cocok dengan seluruh 604 halaman QPC1.
- Perbandingan dengan QPC2 menghasilkan 579 kecocokan dan 25 perbedaan.
- Verifikasi independensi sumber, kompatibilitas Room final, dan sejumlah aspek lisensi masih memerlukan tindak lanjut.

**Catatan:** kecocokan teknis tidak otomatis membuktikan independensi sumber, keabsahan lisensi, atau kelayakan rilis.

---

## 2. Sumber Dataset

### 2.1 Teks Al-Qur'an

- Sumber: Tanzil Project — Uthmani Quran Text
- URL: https://tanzil.net/download/
- Berkas: `quran-uthmani.txt`
- SHA-256:

`6933E133DD56DB778C801BF738848454E43648105A151E8D84D86A7CAE39EC5F`

Berkas lokal dibandingkan dengan unduhan pembanding dari Tanzil. Kedua berkas menghasilkan SHA-256 identik.

Status: **PASS — identik dengan berkas pembanding.**

Batas klaim: belum tersedia checksum resmi penerbit yang dipublikasikan secara terpisah. Oleh karena itu, autentisitas terhadap checksum resmi tetap **UNVERIFIED**.

### 2.2 Metadata Surah, Ayat, Juz, dan Halaman

- Sumber: Tanzil Project `quran-data.xml`
- URL referensi: https://tanzil.net/docs/Quran_Metadata
- Lisensi yang tercantum dalam XML: `cc-by`
- Versi: `1.0`
- SHA-256 XML:

`8867c1d88191472adec9db694b3cd9f135b1a2ef580574d32cf888dcb22c5c7a`

Berkas hasil konversi:
- `quran_mapping.csv`
- `juz_reference.csv`
- `page_reference.csv`

SHA-256:
- `quran_mapping.csv`: `248608564bc54429a7fc0d104743b735290678341fc08bb21bb57513478f67d1`
- `juz_reference.csv`: `9cb99ef4061d008f0ed156f5dcccd388526aafb3ca43d622de6f9c2a32c8bc0f`
- `page_reference.csv`: `7127470fe425e9f564a175b82b41fccc13b0c35ba55aa3f7348264a347763799`

Konversi dilakukan menggunakan `convert_tanzil_metadata.py` versi 1.0 untuk target `build_quran_db.py` revisi 4.

Status: **PASS — konsistensi internal hasil konversi.**

---

## 2.3 Manifest dan Rekam Jejak Konversi

Manifest tersimpan di:
- `dataset-source/conversion_manifest.json`
- `dataset-source/dataset_manifest_NOT_RELEASE.json`

`conversion_manifest.json` mencatat:
- Converter `convert_tanzil_metadata.py` versi 1.0.
- Sumber metadata `quran-data.xml`.
- SHA-256 sumber XML dan file keluaran.
- 17 pemeriksaan konsistensi internal berstatus PASSED.
- `independent_verification`: `NOT_PERFORMED`.
- `release_ready`: `false`.

`dataset_manifest_NOT_RELEASE.json` mencatat:
- Manifest versi 4 dan script revisi 4.
- 114 surah, 6.236 ayat, 604 halaman, dan 30 Juz.
- Status struktur dataset dan format teks: PASSED.
- Keaslian teks terhadap checksum resmi penerbit: UNVERIFIED.
- Verifikasi independen posisi Juz dan halaman: UNVERIFIED.
- Kompatibilitas Room: NOT_TESTED_WITH_ROOM.
- Android instrumented test: NOT_RUN.

Kedua manifest dipertahankan sebagai rekam jejak sumber dan proses. Hasil pembandingan QPC1 tidak otomatis mengubah status verifikasi dalam manifest lama.

Status `NOT_TESTED_WITH_ROOM` dan `NOT_RUN` pada `dataset_manifest_NOT_RELEASE.json` merupakan rekaman kondisi saat manifest tersebut dibuat. Pengujian Room dan instrumentasi Android telah dilakukan setelahnya dan hasil terbarunya dicatat pada Bagian 7 laporan ini. Manifest lama dipertahankan sebagai rekam jejak historis, bukan sebagai representasi seluruh hasil verifikasi terbaru.
## 3. Verifikasi Struktur Dataset

Pemeriksaan sebelumnya mencakup:
- Struktur XML dan atribut metadata.
- Jumlah surah dan ayat.
- Total 6.236 ayat.
- Kelengkapan dan urutan mapping.
- Konsistensi batas Juz.
- Konsistensi batas halaman.
- Round-trip hasil konversi CSV.

Hasil pemeriksaan internal converter: **PASSED**.

Catatan: pemeriksaan ini membuktikan konsistensi struktur terhadap sumber dan aturan konversi, bukan validasi independen terhadap seluruh isi mushaf.

---

## 4. Verifikasi Batas Juz

Berkas: `dataset-source/juz_reference.csv`

Berkas berisi 30 titik awal Juz. Nilai-nilai tersebut merupakan batas Juz dari sumber metadata Tanzil. Kesesuaiannya dengan referensi Mushaf Madinah merupakan pemeriksaan pembanding tambahan, bukan verifikasi independen penuh.

Penting:
- Referensi Juz dan mapping utama berasal dari `quran-data.xml` yang sama.
- Karena itu, pemeriksaan internal bukan verifikasi independen.
- Terdapat sumber pembanding publik yang menunjukkan kesesuaian posisi awal Juz Mushaf Madinah.
- Mushaf Standar Indonesia dapat memiliki perbedaan pada beberapa batas Juz dibandingkan Mushaf Madinah.

Status: **PARTIAL — konsistensi terverifikasi, independensi sumber belum dipastikan.**

Jangan mengganti referensi Mushaf Madinah dengan referensi Mushaf Standar Indonesia tanpa keputusan spesifikasi produk yang eksplisit.

---

## 5. Verifikasi Pemetaan Halaman

### 5.1 Sumber utama

Berkas: `dataset-source/page_reference.csv`

Sumber utama tetap metadata halaman Tanzil dari `quran-data.xml`.

### 5.2 Perbandingan QPC1

Sumber pembanding:
- Repository: https://github.com/zonetecde/mushaf-layout
- Dataset: QPC1
- Dasar metadata yang dijelaskan repository: Quran Foundation `v1_page` dan `line_v1`.

Berkas audit lokal:
`dataset-source/page_reference_qpc1_audit.csv`

Hasil:
- Jumlah halaman: 604
- Halaman unik: 604
- Status cocok: 604
- Status berbeda: 0

SHA-256 berkas audit lokal:

`A372E183DCC5EC3526B9D3E1CD8D62FDFDE345C52B988DA31E425B4DD4A34BB3`

Kesimpulan: **MATCH 604/604**.

Batas klaim: QPC1 merupakan pembanding teknis eksternal, tetapi belum dapat diklaim independen sepenuhnya karena metadata berasal dari ekosistem Quran Foundation. Berkas audit untuk sementara tetap lokal dan belum dimasukkan ke Git.

### 5.3 Perbandingan QPC2

Dataset QPC2 menggunakan metadata tata letak edisi berbeda, yaitu `v2_page` dan `line_v2`.

Hasil:
- Halaman cocok: 579
- Halaman berbeda: 25
- Halaman hilang: 0

Perbedaan bukan otomatis berarti salah satu dataset keliru. QPC1 dan QPC2 merepresentasikan edisi tata letak yang berbeda.

Kesimpulan: QPC2 tidak digunakan untuk mengganti `page_reference.csv`.

Status: **PARTIAL — perbandingan selesai, perbedaan perlu didokumentasikan sebagai perbedaan edisi.**

---

## 6. Catatan Lisensi dan Distribusi

### 6.1 Tanzil

Teks dan metadata harus mengikuti ketentuan penggunaan masing-masing sumber. Atribusi, versi sumber, dan informasi lisensi wajib dipertahankan sesuai ketentuan yang berlaku.

### 6.2 Quran Foundation

Dokumentasi resmi:
- Developer Terms: https://api-docs.quran.foundation/legal/developer-terms/
- Content Sync: https://api-docs.quran.foundation/docs/tutorials/content-sync/getting-started/

Ketentuan yang perlu diperhatikan:
- Konten Quran Foundation mencakup metadata dan materi yang dikembalikan melalui API.
- Penggunaan konten untuk tampilan dalam aplikasi berbeda dari redistribusi dataset mentah.
- Penggunaan salinan offline harus mengikuti mekanisme Content Sync apabila konten tersedia melalui mekanisme tersebut.
- Repository publik atau paket aplikasi tidak boleh diasumsikan otomatis memperoleh hak untuk mendistribusikan ulang data API.

Karena itu, hasil audit QPC1/QPC2 disimpan sebagai bahan verifikasi lokal sementara. Jangan memasukkannya ke dataset produksi atau repository publik sebelum hak penggunaan dan distribusinya dipastikan.

Catatan ini tidak otomatis mengubah status lisensi data Tanzil yang menjadi sumber utama proyek.

---

## 7. Verifikasi Database dan Android — Pembaruan 30 Desember 2026

### 7.1 Identitas Database

File utama:
`app/src/main/assets/quran_NOT_RELEASE.db`

File pembanding:
`dataset-source/quran_NOT_RELEASE.db`

Ukuran:
1.785.856 byte.

SHA-256 kedua file:

`580f50164f4d329bdc234538e71f3e4863bbb321cf0612a05f24690fb8d7ccff`

Status: PASS — kedua file identik secara byte.

### 7.2 Integritas SQLite

Hasil pemeriksaan terhadap database asset:

- PRAGMA integrity_check: `ok`
- PRAGMA foreign_key_check: tidak ditemukan pelanggaran.
- Jumlah quran_surah: 114.
- Jumlah quran_ayah: 6.236.
- Teks kosong: 0.
- ID minimum: 1.
- ID maksimum: 6.236.
- Foreign key: quran_ayah.surah_id mengacu ke quran_surah.id dengan RESTRICT.

Status: PASS.

### 7.3 Pengujian Room dan Android

Konfigurasi:
- Database Room: `hifzmate.db`
- Asset: `quran_NOT_RELEASE.db`
- Schema version: 1
- Metode: `createFromAsset()`

Pengujian instrumentasi menggunakan:

`.\gradlew :app:connectedAndroidTest`

Perangkat:
`2201117TY - Android 13`

Hasil: BUILD SUCCESSFUL.

Pengujian mencakup:
- Pembacaan 114 surah.
- Pembacaan 6.236 ayat.
- Kelengkapan nomor ayat setiap surah.
- Pemeriksaan teks kosong.
- Pemeriksaan ayat pertama dan terakhir.
- Rentang metadata Juz 1–30.
- Rentang halaman 1–604.

Status: PASS untuk pengujian yang telah diimplementasikan.

### 7.4 Verifikasi Database di APK

APK:
`app/build/outputs/apk/debug/app-debug.apk`

SHA-256 database asset di APK:

`580f50164f4d329bdc234538e71f3e4863bbb321cf0612a05f24690fb8d7ccff`

SHA-256 database asset sumber:

`580f50164f4d329bdc234538e71f3e4863bbb321cf0612a05f24690fb8d7ccff`

Hasil perbandingan: IDENTIK.

Status: PASS.

Catatan: hasil ini membuktikan identitas database di APK debug, bukan validasi APK release bertanda tangan.

---

## 8. Temuan yang Masih Terbuka

1. Checksum resmi penerbit untuk teks Tanzil belum tersedia sebagai pembanding independen.
2. Independensi verifikasi batas Juz belum dipastikan.
3. Verifikasi independen batas halaman masih memerlukan peninjauan provenance dan lisensi.
4. Ketentuan lisensi dan distribusi seluruh aset harus dipastikan.
5. Klaim awal mengenai 113 perbedaan belum tervalidasi. Rincian hasil audit:
   - 110 dari 112 surah yang diperiksa memiliki prefix basmalah yang identik secara karakter.
   - Surah At-Tin ayat 1 dan Al-Qadr ayat 1 memiliki variasi urutan tanda diakritik.
   - Teks Surah Hud ayat 13 pada sumber Tanzil dan database saat ini identik.
   - Sumber pembanding dan daftar rinci yang mendasari klaim awal 113 perbedaan belum ditemukan.
   - Tidak ada perubahan teks yang dilakukan berdasarkan temuan ini.
6. URL sumber metadata pada `conversion_manifest.json` masih mencatat `NOT_PROVIDED (isi lewat --source-url)` dan perlu dilengkapi apabila dapat dibuktikan.
7. Spesifikasi edisi Mushaf Madinah versus Mushaf Standar Indonesia harus ditetapkan secara eksplisit.
8. Pengujian APK release bertanda tangan dan proses distribusi final belum dilakukan.

---

## 9. Keputusan Rilis

Status keseluruhan: **NOT RELEASE READY**

Integritas teknis database telah diperiksa melalui:
- Pemeriksaan integritas SQLite.
- Pemeriksaan foreign key.
- Perbandingan hash database sumber dan asset aplikasi.
- Pengujian instrumentasi Android menggunakan Room.
- Pemeriksaan identitas database yang tertanam dalam APK debug.

Dengan demikian, aspek integritas teknis dan kompatibilitas Room telah berhasil diuji pada konfigurasi yang tercatat dalam laporan ini.

Namun, kelayakan distribusi publik masih menunggu:
- Penyelesaian provenance sumber.
- Verifikasi metadata secara independen.
- Kepastian lisensi dan hak distribusi.
- Penetapan spesifikasi edisi mushaf.
- Pengujian APK release dan proses distribusi final.

Keberhasilan pengujian teknis tidak dianggap sebagai sertifikasi pentashihan mushaf atau persetujuan penerbit.

---
## 10. Prinsip Integritas Data

Selama proses verifikasi:
- Jangan mengubah sumber utama hanya untuk memaksa hasil pembanding cocok.
- Jangan menyamakan perbedaan edisi mushaf dengan kesalahan data.
- Jangan menyebut hasil sebagai independen jika provenance sumber belum terbukti.
- Jangan menghapus data audit lokal sebelum hasil dan alasan keputusan terdokumentasi.
- Setiap perubahan dataset harus diikuti regenerasi hash dan pengujian ulang.

Dokumen ini merupakan catatan progres verifikasi, bukan sertifikasi pentashihan mushaf atau pernyataan bahwa dataset telah memperoleh persetujuan penerbit.



## Catatan tambahan: asal quran-data.xml (30 Desember 2026)

- Halaman unduhan: https://tanzil.net/docs/Quran_Metadata#download
- SHA-256 unduhan: 8867c1d88191472adec9db694b3cd9f135b1a2ef580574d32cf888dcb22c5c7a
- Hasil: sama dengan hash di conversion_manifest.json.
- Selisih sebelumnya (423afa57...) terjadi karena 23 baris CRLF diubah menjadi LF di Git. Isi lainnya identik.
- Manifest lama tidak diubah; URL di dalamnya masih NOT_PROVIDED.
- Kecocokan ini tidak membuktikan verifikasi independen batas Juz dan halaman.

## Pemeriksaan manual dengan mushaf cetak (30 Desember 2026)

- Mushaf: Al-Qur'an Hafalan, Cordoba, Rasm Usmani Standar Indonesia, edisi cetak November 2019.
- Pemeriksa awal Juz: Bakri.
- Awal 30 Juz: 23 sama dengan data aplikasi; 7 berbeda (Juz 4, 7, 11, 14, 20, 21, 23), sesuai daftar perbedaan di pedoman Lajnah antara Mushaf Standar Indonesia dan Madinah.
- Juz 26 semula tercatat 45:33, dikoreksi menjadi 46:1 setelah diminta cek ulang (nilai aplikasi sudah diketahui saat itu).
- Halaman awal 114 surah (dari daftar surah) dan isi halaman 3, 22, 50, 582, 604: sama dengan data aplikasi (dibandingkan dengan bantuan AI dari hasil scan).
- Belum dicakup: seluruh 604 batas halaman, verifikasi dengan Mushaf Madinah cetak, dan keaslian teks ayat.
- Status dataset tetap NOT_RELEASE_READY.
