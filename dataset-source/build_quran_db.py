#!/usr/bin/env python3
"""
build_quran_db.py (revisi 4)
Impor dan validasi dataset Al-Qur'an HifzMate -> SQLite (disiapkan untuk Room createFromAsset).

Skrip ini TIDAK mengunduh dan TIDAK mengarang data. Semua isi Al-Qur'an, batas juz, dan
batas halaman harus datang dari berkas sumber yang Anda sediakan dan Anda tahu asalnya.

MASUKAN
  --text                berkas teks Tanzil, format  surah|ayat|teks  (baris '#' = komentar)
  --mapping             CSV  surah,ayat,juz,halaman  (halaman = halaman tempat ayat DIMULAI)
  --juz-reference       CSV  juz,surah,ayat  (30 baris, awal tiap juz) + metadata sumbernya
  --page-reference      CSV  halaman,surah,ayat  (604 baris, ayat pertama yang dimulai di tiap
                        halaman) + metadata sumbernya. Harus dari sumber INDEPENDEN dari --mapping.
  Metadata sumber (nama, URL, lisensi, versi) wajib diisi untuk setiap berkas; tanpa nilai bawaan.

STATUS VALIDASI (dipisah per domain di manifest)
  dataset_structure  struktur surah/ayat, urutan, jumlah, kecocokan mapping dengan teks
  text_format        format berkas teks + isi ayat berupa huruf Arab (BUKAN bukti keaslian)
  text_authenticity  SHA-256 berkas == pin SHA-256 dari penerbit (--text-sha256).
                     Tanpa pin -> UNVERIFIED: skrip TIDAK mengklaim teks sudah dicocokkan
                     dengan penerbit. PASSED hanya berarti berkas identik dengan hash yang
                     Anda nyatakan berasal dari penerbit (asal hash tidak bisa dibuktikan skrip).
  juz_mapping        rentang/urutan juz + posisi tiap ayat terhadap 30 batas juz.
                     Posisi juz PASSED hanya bila referensi juz eksternal DAN dinyatakan
                     independen dari mapping (sumber berbeda). Sumber sama -> UNVERIFIED.
  page_mapping       rentang/urutan halaman  DAN  posisi halaman terhadap referensi independen
Status per pemeriksaan: PASSED | FAILED | SKIPPED (...) | UNVERIFIED (...).
Status keseluruhan "PASSED" hanya bila kelima domain PASSED. Jika ada yang UNVERIFIED atau
SKIPPED -> "NOT_RELEASE_READY". Mode --allow-partial -> "PARTIAL_TEST_ONLY".
"release_ready" di manifest hanya berarti VALIDASI DATA lulus. Kompatibilitas Room tetap
NOT_TESTED sampai uji instrumentasi Android benar-benar dijalankan (lihat --print-room-kotlin).
"Independen" di sini berdasarkan metadata yang Anda nyatakan (berkas/nama/URL beda); skrip
tidak bisa membuktikan independensi sebenarnya.

BERKAS KELUARAN di --out (nama bergantung pada status, supaya rilis lama tidak tertimpa)
  PASSED              quran.db                 + dataset_manifest.json
  NOT_RELEASE_READY   quran_NOT_RELEASE.db     + dataset_manifest_NOT_RELEASE.json
  PARTIAL_TEST_ONLY   quran_PARTIAL_TEST.db    + dataset_manifest_PARTIAL_TEST.json

KODE KELUAR  0 = rilis siap | 1 = masukan/validasi gagal (tidak ada berkas dibuat/diubah) |
             2 = database dibuat tetapi BUKAN rilis (lihat manifest).
MODE LAIN (tidak butuh argumen wajib)
  --self-test           jalankan tes regresi bawaan (data uji SINTETIS, bukan teks Al-Qur'an)
  --print-room-kotlin   cetak dokumentasi Entity/Database/uji instrumentasi Room (Kotlin)
Butuh Python 3.8+.
"""
import argparse
import bisect
import contextlib
import csv
import hashlib
import io
import json
import os
import re
import sqlite3
import sys
import tempfile
import unittest
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path
from unittest import mock

SCRIPT_REVISION = 4
SCHEMA_VERSION = 1          # harus sama dengan @Database(version = 1) di Room
EXPECTED_SURAH = 114
EXPECTED_AYAH = 6236
MAX_PAGE = 604              # Mushaf Madinah
MAX_REPORTED = 5            # jumlah contoh masalah per pemeriksaan

# Domain validasi
D_STRUCT, D_TEXT, D_AUTH, D_JUZ, D_PAGE = (
    "dataset_structure", "text_format", "text_authenticity", "juz_mapping", "page_mapping")
DOMAINS = (D_STRUCT, D_TEXT, D_AUTH, D_JUZ, D_PAGE)

# Jumlah ayat per surah (114 angka). Referensi BAWAAN skrip: hanya dijaga oleh pemeriksaan
# jumlah (114 surah, total 6236); angka per surah TIDAK dicocokkan dengan sumber eksternal.
SURAH_AYAH_COUNTS = [
    7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98,
    135, 112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85,
    54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13, 14, 11,
    11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42, 29, 19, 36, 25,
    22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6,
    3, 5, 4, 5, 6,
]

# Awal 30 juz (surah, ayat). BELUM DIVERIFIKASI dengan sumber independen. Hanya boleh dipakai
# lewat --use-builtin-juz-unverified untuk uji; hasilnya TIDAK PERNAH berstatus PASSED.
BUILTIN_JUZ_STARTS = [
    (1, 1), (2, 142), (2, 253), (3, 93), (4, 24), (4, 148), (5, 82), (6, 111), (7, 88),
    (8, 41), (9, 93), (11, 6), (12, 53), (15, 1), (17, 1), (18, 75), (21, 1), (23, 1),
    (25, 21), (27, 56), (29, 46), (33, 31), (36, 28), (39, 32), (41, 47), (46, 1), (51, 31),
    (58, 1), (67, 1), (78, 1),
]

# Huruf Arab dasar (U+0621-063A, U+0641-064A, U+0671-06D3): bukan harakat/waqaf/angka.
LETTER = re.compile("[\u0621-\u063a\u0641-\u064a\u0671-\u06d3]")
UNEXPECTED = re.compile("[A-Za-z0-9]")   # huruf Latin/angka tidak diharapkan di teks Arab


class InputError(Exception):
    """Kesalahan masukan yang pesannya aman ditampilkan apa adanya ke pengguna."""


# --------------------------------------------------------------------------- util

def _selfcheck():
    if len(SURAH_AYAH_COUNTS) != EXPECTED_SURAH or sum(SURAH_AYAH_COUNTS) != EXPECTED_AYAH:
        raise SystemExit("Kesalahan internal: tabel jumlah ayat per surah tidak berjumlah 114/6236.")
    if len(BUILTIN_JUZ_STARTS) != 30 or BUILTIN_JUZ_STARTS != sorted(set(BUILTIN_JUZ_STARTS)):
        raise SystemExit("Kesalahan internal: tabel awal juz bawaan rusak.")


def sha256_of(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def count_words(text):
    """Jumlah kata = jumlah token (dipisah spasi) yang memuat minimal satu huruf Arab.

    Keterbatasan: (1) bergantung pada spasi dari sumber; (2) tanda waqaf/simbol yang berdiri
    sendiri dilewati, yang menempel ikut kata itu; (3) tidak ada penyesuaian per riwayat/mushaf.
    Cukup sebagai bobot beban hafalan (bukan jumlah kata resmi). Teks asli TIDAK diubah."""
    return sum(1 for tok in text.split() if LETTER.search(tok))


def _pos_problem(s, a):
    """Pesan masalah bila (surah, ayat) di luar rentang standar, selain itu None."""
    if not 1 <= s <= EXPECTED_SURAH:
        return f"surah {s} di luar 1-{EXPECTED_SURAH}"
    if not 1 <= a <= SURAH_AYAH_COUNTS[s - 1]:
        return f"ayat {s}:{a} di luar 1-{SURAH_AYAH_COUNTS[s - 1]}"
    return None


def _norm(x):
    return str(x).strip().lower().rstrip("/")


def _meta(name, url, lic, ver, path=None):
    d = {"source": name, "url": url, "license": lic, "version": ver}
    if path is not None:
        d["file"] = Path(path).name
        d["sha256"] = sha256_of(path)
    return d


def _same_source(m1, m2):
    """True bila dua berkas patut dianggap bersumber sama (berkas identik / nama / URL sama).
    Ini hanya pagar kasar: ketidaksamaan TIDAK membuktikan independensi, hanya yang dinyatakan."""
    return (m1.get("sha256") == m2.get("sha256")
            or _norm(m1["source"]) == _norm(m2["source"])
            or _norm(m1["url"]) == _norm(m2["url"]))


class Report:
    """Hasil pemeriksaan per domain: {domain: {nama: status}}, galat, dan peringatan."""

    def __init__(self):
        self.checks = {d: {} for d in DOMAINS}
        self.notes = {d: {} for d in DOMAINS}      # penjelasan alasan status -> masuk manifest
        self.errors, self.warnings = [], []

    def explain(self, domain, name, text):
        self.notes[domain][name] = text

    def check(self, domain, name, problems):
        if problems:
            self.checks[domain][name] = "FAILED"
            extra = len(problems) - MAX_REPORTED
            for p in problems[:MAX_REPORTED]:
                self.errors.append(f"[{domain}/{name}] {p}")
            if extra > 0:
                self.errors.append(f"[{domain}/{name}] ... dan {extra} masalah lain")
        else:
            self.checks[domain][name] = "PASSED"

    def skip(self, domain, name, why):
        self.checks[domain][name] = f"SKIPPED ({why})"

    def unverified(self, domain, name, why):
        self.checks[domain][name] = f"UNVERIFIED ({why})"

    def domain_status(self, domain):
        vals = list(self.checks[domain].values())
        if any(v == "FAILED" for v in vals):
            return "FAILED"
        if not vals or any(v.startswith("SKIPPED") for v in vals):
            return "SKIPPED"
        if any(v.startswith("UNVERIFIED") for v in vals):
            return "UNVERIFIED"
        return "PASSED"

    def not_ready_reasons(self):
        out = []
        for d in DOMAINS:
            for n, v in self.checks[d].items():
                if v.startswith(("SKIPPED", "UNVERIFIED")):
                    out.append(f"{d}/{n}: {v}")
            if not self.checks[d]:
                out.append(f"{d}: tidak ada pemeriksaan yang dijalankan")
        return out

    @property
    def ok(self):
        return not self.errors


# ------------------------------------------------------------------------ pembacaan

def read_text(path):
    rows, problems = [], []
    try:
        raw = Path(path).read_text(encoding="utf-8-sig")
    except FileNotFoundError:
        raise InputError(f"Berkas teks tidak ditemukan: {path}")
    except UnicodeDecodeError:
        raise InputError(f"Berkas teks bukan UTF-8 yang valid: {path}")
    for ln, line in enumerate(raw.splitlines(), 1):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|", 2)
        if len(parts) != 3 or not parts[0].isdigit() or not parts[1].isdigit():
            problems.append(f"baris {ln}: format bukan 'surah|ayat|teks'")
            continue
        rows.append((int(parts[0]), int(parts[1]), parts[2]))
    return rows, problems


def _read_int_csv(path, cols, label):
    """Baca CSV berkolom bilangan bulat. Mengembalikan ([(nomor_baris, (nilai...))], masalah)."""
    rows, problems = [], []
    try:
        f = open(path, encoding="utf-8-sig", newline="")
    except FileNotFoundError:
        raise InputError(f"Berkas {label} tidak ditemukan: {path}")
    with f:
        try:
            reader = csv.DictReader(f)
            header = [h.strip() for h in (reader.fieldnames or [])]
            missing = [c for c in cols if c not in header]
            if missing:
                raise InputError(f"CSV {label} harus punya kolom {','.join(cols)}. "
                                 f"Kolom yang hilang: {', '.join(missing)}. Kolom yang ada: {header}")
            reader.fieldnames = header
            for ln, r in enumerate(reader, 2):
                try:
                    vals = tuple(int(str(r[c]).strip()) for c in cols)
                except (TypeError, ValueError, AttributeError):
                    problems.append(f"baris CSV {ln}: nilai kosong atau bukan bilangan bulat")
                    continue
                rows.append((ln, vals))
        except UnicodeDecodeError:
            raise InputError(f"Berkas {label} bukan UTF-8 yang valid: {path}")
    return rows, problems


def read_mapping(path):
    """Baca CSV mapping. Mengembalikan (dict (surah,ayat)->(juz,halaman), daftar masalah).
    Pemeriksaan rentang juz/halaman dilakukan di validate() agar masuk domain yang tepat."""
    rows, problems = _read_int_csv(path, ("surah", "ayat", "juz", "halaman"), "mapping")
    mapping = {}
    for ln, (s, a, j, p) in rows:
        msg = _pos_problem(s, a)
        if msg:
            problems.append(f"baris CSV {ln}: {msg}")
        if (s, a) in mapping:
            problems.append(f"baris CSV {ln}: pasangan {s}:{a} ganda")
        mapping[(s, a)] = (j, p)
    return mapping, problems


def _raise_reference_errors(label, problems):
    if problems:
        shown = problems[:10]
        if len(problems) > 10:
            shown.append(f"... dan {len(problems) - 10} masalah lain")
        raise InputError(f"Referensi {label} tidak valid:\n  - " + "\n  - ".join(shown))


def parse_juz_reference(path):
    """Validasi ketat CSV juz,surah,ayat. Mengembalikan 30 awal juz terurut, atau InputError."""
    rows, problems = _read_int_csv(path, ("juz", "surah", "ayat"), "referensi juz")
    by_juz, seen_start = {}, {}
    for ln, (j, s, a) in rows:
        if not 1 <= j <= 30:
            problems.append(f"baris {ln}: nomor juz {j} di luar 1-30")
        msg = _pos_problem(s, a)
        if msg:
            problems.append(f"baris {ln}: {msg}")
        if j in by_juz:
            problems.append(f"baris {ln}: nomor juz {j} ganda (sudah ada di baris {by_juz[j][0]})")
        else:
            by_juz[j] = (ln, (s, a))
        if (s, a) in seen_start and seen_start[(s, a)] != j:
            problems.append(f"baris {ln}: awal {s}:{a} dipakai dua juz ({seen_start[(s, a)]} dan {j})")
        seen_start.setdefault((s, a), j)
    if len(rows) != 30:
        problems.append(f"jumlah baris data {len(rows)}, harus tepat 30")
    absent = sorted(set(range(1, 31)) - set(by_juz))
    if absent:
        problems.append(f"nomor juz tidak ada: {absent}")
    if 1 in by_juz and by_juz[1][1] != (1, 1):
        problems.append(f"juz 1 harus dimulai di 1:1, bukan {by_juz[1][1][0]}:{by_juz[1][1][1]}")
    for j in range(2, 31):
        if j in by_juz and j - 1 in by_juz and by_juz[j][1] <= by_juz[j - 1][1]:
            problems.append(f"urutan rusak: juz {j} mulai {by_juz[j][1]} tidak setelah "
                            f"juz {j - 1} ({by_juz[j - 1][1]})")
    _raise_reference_errors("juz", problems)
    return [by_juz[j][1] for j in range(1, 31)]


def parse_page_reference(path):
    """Validasi ketat CSV halaman,surah,ayat (604 baris). Mengembalikan 604 awal halaman.

    Asumsi (belum dibuktikan oleh skrip): tiap halaman punya minimal satu ayat yang dimulai di
    sana, sehingga awal halaman menaik ketat. Bila sumber Anda tidak memenuhi itu, berkas ditolak
    dan semantik pemetaan perlu ditinjau manual."""
    rows, problems = _read_int_csv(path, ("halaman", "surah", "ayat"), "referensi halaman")
    by_page, seen_start = {}, {}
    for ln, (p, s, a) in rows:
        if not 1 <= p <= MAX_PAGE:
            problems.append(f"baris {ln}: halaman {p} di luar 1-{MAX_PAGE}")
        msg = _pos_problem(s, a)
        if msg:
            problems.append(f"baris {ln}: {msg}")
        if p in by_page:
            problems.append(f"baris {ln}: nomor halaman {p} ganda (sudah ada di baris {by_page[p][0]})")
        else:
            by_page[p] = (ln, (s, a))
        if (s, a) in seen_start and seen_start[(s, a)] != p:
            problems.append(f"baris {ln}: awal {s}:{a} dipakai dua halaman "
                            f"({seen_start[(s, a)]} dan {p})")
        seen_start.setdefault((s, a), p)
    if len(rows) != MAX_PAGE:
        problems.append(f"jumlah baris data {len(rows)}, harus tepat {MAX_PAGE}")
    absent = sorted(set(range(1, MAX_PAGE + 1)) - set(by_page))
    if absent:
        problems.append(f"nomor halaman tidak ada: {absent[:10]}{'...' if len(absent) > 10 else ''}")
    if 1 in by_page and by_page[1][1] != (1, 1):
        problems.append(f"halaman 1 harus dimulai di 1:1, bukan {by_page[1][1][0]}:{by_page[1][1][1]}")
    for p in range(2, MAX_PAGE + 1):
        if p in by_page and p - 1 in by_page and by_page[p][1] <= by_page[p - 1][1]:
            problems.append(f"urutan rusak: halaman {p} mulai {by_page[p][1]} tidak setelah "
                            f"halaman {p - 1} ({by_page[p - 1][1]})")
    _raise_reference_errors("halaman", problems)
    return [by_page[p][1] for p in range(1, MAX_PAGE + 1)]


def load_juz_reference(a, mapping_meta):
    """Kembalikan (30 awal juz, info untuk manifest)."""
    if a.juz_reference is None:
        return list(BUILTIN_JUZ_STARTS), {
            "origin": "builtin-unverified",
            "note": "Tabel bawaan skrip; BELUM diverifikasi dengan sumber independen."}
    starts = parse_juz_reference(a.juz_reference)
    info = _meta(a.juz_reference_source_name, a.juz_reference_source_url,
                 a.juz_reference_license, a.juz_reference_version, a.juz_reference)
    info["origin"] = "external"
    info["independent_of_mapping"] = not _same_source(info, mapping_meta)
    return starts, info


def load_page_reference(a, mapping_meta):
    """Kembalikan (604 awal halaman atau None, info untuk manifest)."""
    if a.page_reference is None:
        return None, {"origin": "none",
                      "note": "Tidak ada referensi halaman; posisi halaman TIDAK diverifikasi."}
    starts = parse_page_reference(a.page_reference)
    info = _meta(a.page_reference_source_name, a.page_reference_source_url,
                 a.page_reference_license, a.page_reference_version, a.page_reference)
    info["origin"] = "external"
    info["independent_of_mapping"] = not _same_source(info, mapping_meta)
    return starts, info


# ---------------------------------------------------------------------- validasi

def check_text_authenticity(report, text_meta, pin):
    """Domain text_authenticity: bandingkan SHA-256 berkas teks dengan pin dari penerbit.

    Tanpa pin -> UNVERIFIED (skrip tidak boleh mengklaim teks sudah diverifikasi).
    Pin cocok -> PASSED; pin tidak cocok -> FAILED. text_meta["sha256_pin"] diisi di sini."""
    name = "sha256_berkas_vs_pin_penerbit"
    if pin is None:
        text_meta["sha256_pin"] = "NOT_PROVIDED"
        report.unverified(D_AUTH, name, "tidak ada --text-sha256 dari penerbit")
        report.explain(D_AUTH, name, "Keaslian teks TIDAK diverifikasi: tidak ada pin SHA-256 dari "
                                     "penerbit. Hanya format teks yang diperiksa (domain text_format).")
        report.warnings.append("Tidak ada --text-sha256 dari penerbit: keaslian teks terhadap sumber "
                               "TIDAK diverifikasi (hanya format dan SHA-256 berkas yang dicatat).")
        return
    ok = pin == text_meta["sha256"]
    text_meta["sha256_pin"] = "MATCHED" if ok else "MISMATCH"
    report.check(D_AUTH, name,
                 [] if ok else [f"SHA-256 berkas {text_meta['sha256']} != pin {pin}"])
    report.explain(D_AUTH, name,
                   "SHA-256 berkas identik dengan pin yang dinyatakan berasal dari penerbit. "
                   "Skrip tidak dapat membuktikan bahwa pin itu memang dari penerbit." if ok else
                   "SHA-256 berkas berbeda dari pin: berkas bukan salinan identik sumber yang dinyatakan.")


def validate(rows, mapping, juz_starts, page_starts=None, *, juz_external=True,
             juz_independent=False, page_independent=False, allow_partial=False):
    """Jalankan semua pemeriksaan struktur/format/juz/halaman; hasil per domain ada di Report.checks.
    (Domain text_authenticity diisi terpisah oleh check_text_authenticity.)

    juz_external      False bila juz_starts adalah tabel bawaan (posisi juz -> UNVERIFIED).
    juz_independent   True hanya bila referensi juz dinyatakan bersumber independen dari mapping.
                      Bawaan False: pemanggil yang lupa mengisi tidak bisa mendapat PASSED.
    page_starts       604 awal halaman dari referensi, atau None.
    page_independent  True hanya bila referensi halaman dinyatakan bersumber independen."""
    r = Report()
    keys = [(s, a) for s, a, _ in rows]

    # --- A. struktur surah dan ayat
    dup = [k for k, n in Counter(keys).items() if n > 1]
    r.check(D_STRUCT, "tidak_ada_duplikat", [f"ayat ganda {s}:{a}" for s, a in dup])

    order = []
    ps, pa = 0, 0
    for s, a in keys:
        ok = (a == pa + 1) if s == ps else (s == ps + 1 and a == 1)
        if not ok:
            order.append(f"urutan/kontinuitas rusak di {s}:{a} (sebelumnya {ps}:{pa})")
            break
        ps, pa = s, a
    r.check(D_STRUCT, "urutan_dan_awal_ayat_1", order)

    counts = Counter(s for s, _ in keys)
    if allow_partial:
        over = []
        for s in sorted(counts):
            if 1 <= s <= EXPECTED_SURAH:
                mx = max(a for ss, a in keys if ss == s)
                if mx > SURAH_AYAH_COUNTS[s - 1]:
                    over.append(f"surah {s}: ayat {mx} > {SURAH_AYAH_COUNTS[s - 1]}")
            else:
                over.append(f"surah {s} di luar 1-{EXPECTED_SURAH}")
        r.check(D_STRUCT, "ayat_tidak_melebihi_standar", over)
        r.skip(D_STRUCT, "jumlah_surah_ayat_lengkap", "mode partial")
    else:
        probs = []
        if len(counts) != EXPECTED_SURAH or min(counts, default=0) != 1 \
                or max(counts, default=0) != EXPECTED_SURAH:
            probs.append(f"surah ada {len(counts)}, seharusnya {EXPECTED_SURAH} (1..{EXPECTED_SURAH})")
        if len(rows) != EXPECTED_AYAH:
            probs.append(f"jumlah ayat {len(rows)}, seharusnya {EXPECTED_AYAH}")
        for s in range(1, EXPECTED_SURAH + 1):
            if counts.get(s, 0) != SURAH_AYAH_COUNTS[s - 1]:
                probs.append(f"surah {s}: {counts.get(s, 0)} ayat, standar {SURAH_AYAH_COUNTS[s - 1]}")
        if not keys or keys[-1] != (114, 6):
            probs.append("ayat terakhir bukan 114:6")
        r.check(D_STRUCT, "jumlah_surah_ayat_lengkap", probs)
    r.warnings.append("Jumlah ayat per surah dibandingkan dengan tabel bawaan skrip (dijaga total "
                      "6236), bukan dengan sumber eksternal.")

    # --- B. teks
    empty = []
    for s, a, t in rows:
        if not t.strip():
            empty.append(f"teks kosong di {s}:{a}")
        elif not LETTER.search(t):
            empty.append(f"tidak ada huruf Arab di {s}:{a}")
        elif UNEXPECTED.search(t):
            empty.append(f"ada huruf Latin/angka tak terduga di {s}:{a}")
        elif count_words(t) < 1:
            empty.append(f"word_count < 1 di {s}:{a}")
    r.check(D_TEXT, "teks_arab_dan_word_count", empty)

    # --- C. kecocokan mapping dengan teks
    kset, mset = set(keys), set(mapping)
    mism = []
    if kset - mset:
        mism.append(f"{len(kset - mset)} ayat pada teks tidak punya pemetaan, mis. {sorted(kset - mset)[:3]}")
    if mset - kset:
        mism.append(f"{len(mset - kset)} baris mapping tanpa ayat pada teks, mis. {sorted(mset - kset)[:3]}")
    r.check(D_STRUCT, "mapping_cocok_dengan_teks", mism)
    if mism:                      # pemeriksaan juz/halaman tak bermakna bila kunci tidak cocok
        r.skip(D_JUZ, "juz_rentang_urutan", "mapping tidak cocok dengan teks")
        r.skip(D_JUZ, "juz_posisi_vs_referensi", "mapping tidak cocok dengan teks")
        r.skip(D_PAGE, "halaman_rentang_urutan", "mapping tidak cocok dengan teks")
        r.skip(D_PAGE, "halaman_posisi_vs_referensi_independen", "mapping tidak cocok dengan teks")
        return r

    # --- D. juz
    rng, prev = [], 0
    for k in keys:
        j = mapping[k][0]
        if not 1 <= j <= 30:
            rng.append(f"{k[0]}:{k[1]} juz {j} di luar 1-30")
    for k in keys:
        j = mapping[k][0]
        if j < prev:
            rng.append(f"juz menurun di {k[0]}:{k[1]} ({prev} -> {j})")
            break
        prev = j
    if not allow_partial:
        missing = sorted(set(range(1, 31)) - {mapping[k][0] for k in keys})
        if missing:
            rng.append(f"juz tidak terpetakan: {missing}")
    r.check(D_JUZ, "juz_rentang_urutan", rng)

    wrong = []
    for k in keys:
        expected = bisect.bisect_right(juz_starts, k)
        if mapping[k][0] != expected:
            wrong.append(f"{k[0]}:{k[1]} juz {mapping[k][0]}, seharusnya {expected}")
    jname = "juz_posisi_vs_referensi"
    if wrong:
        r.check(D_JUZ, jname, wrong)
        r.explain(D_JUZ, jname, "Ada ayat yang juz-nya berbeda dari referensi juz.")
    elif not juz_external:
        r.unverified(D_JUZ, jname,
                     "referensi juz bawaan skrip belum diverifikasi; pakai --juz-reference")
        r.explain(D_JUZ, jname, "Memakai tabel awal juz bawaan skrip yang belum diverifikasi sumber "
                                "independen; cocok dengan tabel itu bukan bukti kebenaran.")
    elif not juz_independent:
        r.unverified(D_JUZ, jname,
                     "cocok dengan referensi, tetapi referensi juz tidak independen dari mapping "
                     "(berkas/nama/URL sumber sama)")
        r.explain(D_JUZ, jname, "Referensi juz dan mapping bersumber sama (berkas, nama sumber, atau "
                                "URL sama), jadi kecocokan tidak membuktikan juz benar. Sediakan "
                                "referensi juz dari sumber berbeda untuk mendapat PASSED.")
    else:
        r.check(D_JUZ, jname, [])
        r.explain(D_JUZ, jname, "Semua ayat cocok dengan referensi juz eksternal yang dinyatakan "
                                "independen dari mapping (independensi berdasarkan metadata yang "
                                "dinyatakan, tidak dibuktikan skrip).")
    if r.checks[D_JUZ][jname] != "PASSED":
        r.warnings.append("Kebenaran juz per ayat BELUM terverifikasi independen "
                          f"({r.checks[D_JUZ][jname]}).")

    # --- E. halaman: (1) rentang & urutan  vs  (2) kebenaran posisi
    rng, prev = [], 0
    for k in keys:
        p = mapping[k][1]
        if not 1 <= p <= MAX_PAGE:
            rng.append(f"{k[0]}:{k[1]} halaman {p} di luar 1-{MAX_PAGE}")
    for k in keys:
        p = mapping[k][1]
        if p < prev:
            rng.append(f"halaman menurun di {k[0]}:{k[1]} ({prev} -> {p})")
            break
        prev = p
    if keys and not allow_partial:
        if mapping[keys[0]][1] != 1:
            rng.append("ayat pertama harus berada di halaman 1")
        if mapping[keys[-1]][1] != MAX_PAGE:
            rng.append(f"ayat terakhir harus berada di halaman {MAX_PAGE}")
    r.check(D_PAGE, "halaman_rentang_urutan", rng)

    pages = sorted({mapping[k][1] for k in keys})
    jumps = [(a, b) for a, b in zip(pages, pages[1:]) if b - a > 1]
    if jumps:
        r.warnings.append(f"halaman loncat (tak ada ayat dimulai di halaman antara): {jumps[:5]}. "
                          "Mungkin wajar untuk ayat yang melintasi halaman; cek dengan sumber.")
    if not allow_partial and len(pages) != MAX_PAGE:
        r.warnings.append(f"halaman terpetakan {len(pages)} dari {MAX_PAGE}; cek semantik halaman sumber.")

    name = "halaman_posisi_vs_referensi_independen"
    if page_starts is None:
        r.unverified(D_PAGE, name, "tidak ada --page-reference; posisi halaman tidak dibandingkan "
                                   "dengan sumber independen")
        r.explain(D_PAGE, name, "Tidak ada referensi halaman, posisi halaman tidak diverifikasi.")
    else:
        wrong = []
        for k in keys:
            expected = bisect.bisect_right(page_starts, k)
            if mapping[k][1] != expected:
                wrong.append(f"{k[0]}:{k[1]} halaman {mapping[k][1]}, referensi {expected}")
        if wrong:
            r.check(D_PAGE, name, wrong)
            r.explain(D_PAGE, name, "Ada ayat yang halamannya berbeda dari referensi halaman.")
        elif not page_independent:
            r.unverified(D_PAGE, name, "cocok dengan referensi, tetapi referensi tidak independen "
                                       "dari mapping (berkas/nama/URL sumber sama)")
            r.explain(D_PAGE, name, "Referensi halaman dan mapping bersumber sama, jadi kecocokan "
                                    "tidak membuktikan halaman benar.")
        else:
            r.check(D_PAGE, name, [])
            r.explain(D_PAGE, name, "Semua ayat cocok dengan referensi halaman eksternal yang "
                                    "dinyatakan independen dari mapping.")
    if r.checks[D_PAGE][name] != "PASSED":
        r.warnings.append("Kebenaran nomor halaman per ayat BELUM terverifikasi independen. "
                          "Pemeriksaan rentang/urutan hanya menangkap kerusakan kasar.")
    return r


# --------------------------------------------------------------------------- SQLite

# Satu pernyataan per elemen: dijalankan di dalam SATU transaksi (executescript akan
# meng-COMMIT lebih dulu sehingga tidak dipakai).
DDL_STATEMENTS = [
    """CREATE TABLE quran_surah (
    id INTEGER NOT NULL,
    ayah_count INTEGER NOT NULL,
    PRIMARY KEY(id)
)""",
    """CREATE TABLE quran_ayah (
    id INTEGER NOT NULL,
    surah_id INTEGER NOT NULL,
    ayah_number INTEGER NOT NULL,
    text_uthmani TEXT NOT NULL,
    word_count INTEGER NOT NULL,
    juz INTEGER NOT NULL,
    page INTEGER NOT NULL,
    PRIMARY KEY(id),
    FOREIGN KEY(surah_id) REFERENCES quran_surah(id) ON UPDATE RESTRICT ON DELETE RESTRICT
)""",
    "CREATE UNIQUE INDEX index_quran_ayah_surah_id_ayah_number ON quran_ayah(surah_id, ayah_number)",
    "CREATE INDEX index_quran_ayah_juz ON quran_ayah(juz)",
    "CREATE INDEX index_quran_ayah_page ON quran_ayah(page)",
]

# Spesifikasi skema yang HARUS sama dengan Entity Kotlin (lihat penjelasan Room).
# Ini cek skema internal terhadap spesifikasi di bawah; BUKAN pengujian oleh Room itu sendiri.
# columns: (nama, tipe, notnull, posisi_pk) | foreign_keys: (tabel_ref, dari, ke, on_update, on_delete)
# indices: (nama, unik, kolom...)
ROOM_SCHEMA = {
    "quran_surah": {
        "columns": [("id", "INTEGER", 1, 1), ("ayah_count", "INTEGER", 1, 0)],
        "foreign_keys": [],
        "indices": [],
    },
    "quran_ayah": {
        "columns": [("id", "INTEGER", 1, 1), ("surah_id", "INTEGER", 1, 0),
                    ("ayah_number", "INTEGER", 1, 0), ("text_uthmani", "TEXT", 1, 0),
                    ("word_count", "INTEGER", 1, 0), ("juz", "INTEGER", 1, 0),
                    ("page", "INTEGER", 1, 0)],
        "foreign_keys": [("quran_surah", "surah_id", "id", "RESTRICT", "RESTRICT")],
        "indices": [("index_quran_ayah_surah_id_ayah_number", True, ("surah_id", "ayah_number")),
                    ("index_quran_ayah_juz", False, ("juz",)),
                    ("index_quran_ayah_page", False, ("page",))],
    },
}


# Dokumentasi Room (Kotlin). Dicetak lewat --print-room-kotlin. Harus tetap sama dengan
# ROOM_SCHEMA / DDL_STATEMENTS di atas; bila salah satu berubah, ubah ketiganya bersama.
ROOM_KOTLIN_DOC = r'''
// ============================================================================
// DOKUMENTASI KOMPATIBILITAS ROOM  (disusun dari ROOM_SCHEMA di build_quran_db.py)
// STATUS: BELUM DIUJI dengan Room. Jangan menyatakan kompatibel sebelum uji
//         instrumentasi di bagian 4 benar-benar dijalankan dan lulus.
// ============================================================================

// ---- 1. Entity (nama tabel, kolom, tipe, PK, FK, index harus persis seperti ini) ----
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "quran_surah")
data class SurahEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: Int,                  // INTEGER NOT NULL, PK
    @ColumnInfo(name = "ayah_count") val ayahCount: Int                // INTEGER NOT NULL
)

@Entity(
    tableName = "quran_ayah",
    foreignKeys = [
        ForeignKey(
            entity = SurahEntity::class,
            parentColumns = ["id"],
            childColumns = ["surah_id"],
            onUpdate = ForeignKey.RESTRICT,
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        // Nama indeks default Room: index_<tabel>_<kolom1>_<kolom2>; sama dengan di database.
        Index(value = ["surah_id", "ayah_number"], unique = true),     // index_quran_ayah_surah_id_ayah_number
        Index(value = ["juz"]),                                        // index_quran_ayah_juz
        Index(value = ["page"])                                        // index_quran_ayah_page
    ]
)
data class AyahEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: Int,                  // INTEGER NOT NULL, PK (tanpa autoGenerate)
    @ColumnInfo(name = "surah_id") val surahId: Int,                   // INTEGER NOT NULL, FK -> quran_surah.id
    @ColumnInfo(name = "ayah_number") val ayahNumber: Int,             // INTEGER NOT NULL
    @ColumnInfo(name = "text_uthmani") val textUthmani: String,        // TEXT NOT NULL
    @ColumnInfo(name = "word_count") val wordCount: Int,               // INTEGER NOT NULL
    @ColumnInfo(name = "juz") val juz: Int,                            // INTEGER NOT NULL
    @ColumnInfo(name = "page") val page: Int                           // INTEGER NOT NULL (halaman awal ayat)
)

// ---- 2. Database: @Database(version = 1) dan createFromAsset() ----
import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Dao
interface QuranDao {
    @Query("SELECT * FROM quran_ayah WHERE surah_id = :surahId AND ayah_number = :ayah")
    suspend fun getAyah(surahId: Int, ayah: Int): AyahEntity?

    @Query("SELECT COUNT(*) FROM quran_ayah")
    suspend fun countAyah(): Int
}

@Database(
    entities = [SurahEntity::class, AyahEntity::class],
    version = 1,              // HARUS sama dengan SCHEMA_VERSION = 1 di skrip (PRAGMA user_version)
    exportSchema = true       // simpan JSON skema agar perubahan skema mudah ditinjau
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun quranDao(): QuranDao

    companion object {
        const val DB_NAME = "hifzmate.db"          // nama berkas database di perangkat
        const val ASSET_NAME = "quran.db"          // berkas di app/src/main/assets/ (hasil skrip, status PASSED)

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, DB_NAME)
                .createFromAsset(ASSET_NAME)
                // JANGAN pakai fallbackToDestructiveMigration() untuk data Al-Qur'an ini.
                .build()
    }
}

// Catatan penting createFromAsset():
//  * Database dibuat skrip TANPA tabel room_master_table. Pada pembukaan pertama Room mendeteksi
//    "pre-packaged database", memvalidasi skema terhadap Entity (tabel, kolom, tipe, notNull,
//    PK, FK, indeks), lalu menulis identity hash sendiri. Skema tidak cocok -> IllegalStateException.
//  * PRAGMA user_version di aset (1) harus sama dengan version di @Database. Kalau nanti versi
//    naik ke 2, siapkan Migration dan perbarui SCHEMA_VERSION + aset bersama-sama.
//  * Aset disalin hanya saat berkas database belum ada di perangkat. Saat uji, hapus dulu
//    dengan context.deleteDatabase(DB_NAME).
//  * Berkas hasil mode uji (quran_NOT_RELEASE.db / quran_PARTIAL_TEST.db) JANGAN dimasukkan ke
//    aplikasi rilis. Untuk uji Room dengan data sebagian, ganti ASSET_NAME dan sesuaikan
//    angka jumlah pada tes di bawah.

// ---- 3. Dependensi uji (app/build.gradle) ----
// androidTestImplementation("androidx.test.ext:junit:<versi>")
// androidTestImplementation("androidx.test:runner:<versi>")
// androidTestImplementation("androidx.room:room-testing:<versi room>")   // opsional
// android { defaultConfig { testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" } }
// Letakkan salinan quran.db yang SAMA dengan aset aplikasi di app/src/main/assets/ (atau
// app/src/androidTest/assets/ dengan nama aset yang sesuai).

// ---- 4. Contoh uji instrumentasi: app/src/androidTest/java/.../PrepackagedQuranDbTest.kt ----
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrepackagedQuranDbTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase

    @Before fun setUp() {
        ctx.deleteDatabase(AppDatabase.DB_NAME)              // paksa penyalinan aset baru
        db = Room.databaseBuilder(ctx, AppDatabase::class.java, AppDatabase.DB_NAME)
            .createFromAsset(AppDatabase.ASSET_NAME)
            .build()
        db.openHelper.writableDatabase                       // memaksa salin aset + validasi skema Room
    }

    @After fun tearDown() {
        db.close()
        ctx.deleteDatabase(AppDatabase.DB_NAME)
    }

    private fun scalar(sql: String): Int =
        db.openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getInt(0) }

    @Test fun roomAcceptsPrepackagedSchema() {
        // Bila skema aset tidak cocok dengan Entity, setUp() sudah melempar IllegalStateException.
        assertTrue(db.isOpen)
        assertEquals(1, scalar("PRAGMA user_version"))
    }

    @Test fun countsMatchFullDataset() {                     // hanya untuk quran.db lengkap
        assertEquals(114, scalar("SELECT COUNT(*) FROM quran_surah"))
        assertEquals(6236, scalar("SELECT COUNT(*) FROM quran_ayah"))
        assertEquals(30, scalar("SELECT COUNT(DISTINCT juz) FROM quran_ayah"))
        assertEquals(1, scalar("SELECT MIN(page) FROM quran_ayah"))
        assertEquals(604, scalar("SELECT MAX(page) FROM quran_ayah"))
    }

    @Test fun foreignKeysAndIntegrityAreClean() {
        db.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use {
            assertEquals(0, it.count)
        }
        db.openHelper.readableDatabase.query("PRAGMA integrity_check").use {
            it.moveToFirst(); assertEquals("ok", it.getString(0))
        }
    }

    @Test fun daoReadsEntityMapping() = runBlocking {
        val first = db.quranDao().getAyah(1, 1)
        assertNotNull(first)
        assertTrue(first!!.wordCount >= 1 && first.juz == 1 && first.page == 1)
        assertEquals(6236, db.quranDao().countAyah())
    }
}

// Kompatibilitas Room baru boleh dinyatakan LULUS bila PrepackagedQuranDbTest dijalankan
// (./gradlew connectedAndroidTest) pada perangkat/emulator terhadap quran.db hasil skrip, dan
// semuanya hijau. Sampai itu terjadi, status di manifest tetap NOT_TESTED_WITH_ROOM.
'''


def verify_room_schema(conn):
    """Bandingkan skema SQLite nyata dengan ROOM_SCHEMA. Mengembalikan daftar masalah."""
    problems = []
    tables = {r[0] for r in conn.execute(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")}
    for extra in sorted(tables - set(ROOM_SCHEMA)):
        problems.append(f"tabel tak terduga: {extra}")
    for t, spec in ROOM_SCHEMA.items():
        if t not in tables:
            problems.append(f"tabel hilang: {t}")
            continue
        cols = [(r[1], (r[2] or "").upper(), r[3], r[5])
                for r in conn.execute(f"PRAGMA table_info({t})")]
        if cols != spec["columns"]:
            problems.append(f"{t}: kolom {cols} != {spec['columns']}")
        fks = sorted((r[2], r[3], r[4], r[5].upper(), r[6].upper())
                     for r in conn.execute(f"PRAGMA foreign_key_list({t})"))
        if fks != sorted(spec["foreign_keys"]):
            problems.append(f"{t}: foreign key {fks} != {sorted(spec['foreign_keys'])}")
        idx = []
        for r in conn.execute(f"PRAGMA index_list({t})"):
            if r[3] != "c":          # lewati indeks otomatis (PRIMARY KEY/UNIQUE constraint)
                continue
            cols_i = tuple(x[2] for x in conn.execute(f"PRAGMA index_info({r[1]})"))
            idx.append((r[1], bool(r[2]), cols_i))
        if sorted(idx) != sorted(spec["indices"]):
            problems.append(f"{t}: indeks {sorted(idx)} != {sorted(spec['indices'])}")
    return problems


def _remove_db_files(path):
    for suffix in ("", "-journal", "-wal", "-shm"):
        p = Path(str(path) + suffix)
        if p.exists():
            p.unlink()


def build_database(rows, mapping, tmp_path):
    """Bangun database ke berkas sementara `tmp_path`, lalu verifikasi.

    DDL + seluruh INSERT + user_version berada dalam SATU transaksi eksplisit (BEGIN IMMEDIATE
    ... COMMIT; ROLLBACK bila gagal). Berkas tujuan akhir TIDAK disentuh di sini. Bila apa pun
    gagal, berkas sementara dihapus dan pengecualian diteruskan."""
    tmp_path = Path(tmp_path)
    _remove_db_files(tmp_path)
    counts = Counter(s for s, _, _ in rows)
    conn = None
    try:
        conn = sqlite3.connect(str(tmp_path), isolation_level=None)   # transaksi dikelola manual
        conn.execute("PRAGMA foreign_keys = ON")
        conn.execute("BEGIN IMMEDIATE")
        try:
            for stmt in DDL_STATEMENTS:
                conn.execute(stmt)
            conn.executemany("INSERT INTO quran_surah VALUES (?, ?)", sorted(counts.items()))
            conn.executemany(
                "INSERT INTO quran_ayah VALUES (?, ?, ?, ?, ?, ?, ?)",
                [(i, s, a, t, count_words(t), *mapping[(s, a)])
                 for i, (s, a, t) in enumerate(rows, 1)])
            conn.execute(f"PRAGMA user_version = {SCHEMA_VERSION}")
            conn.execute("COMMIT")
        except BaseException:
            try:
                conn.execute("ROLLBACK")
            except sqlite3.Error:
                pass
            raise
        if conn.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
            raise RuntimeError("PRAGMA integrity_check gagal")
        if conn.execute("PRAGMA foreign_key_check").fetchall():
            raise RuntimeError("PRAGMA foreign_key_check menemukan pelanggaran")
        if conn.execute("PRAGMA user_version").fetchone()[0] != SCHEMA_VERSION:
            raise RuntimeError("user_version tidak sesuai SCHEMA_VERSION")
        n = conn.execute("SELECT COUNT(*) FROM quran_ayah").fetchone()[0]
        if n != len(rows):
            raise RuntimeError(f"jumlah baris {n} != {len(rows)}")
        schema_problems = verify_room_schema(conn)
        if schema_problems:
            raise RuntimeError("skema tidak sesuai spesifikasi Room: " + "; ".join(schema_problems))
        conn.close()
        conn = None
    except BaseException:
        if conn is not None:
            conn.close()
            conn = None
        _remove_db_files(tmp_path)
        raise
    finally:
        if conn is not None:
            conn.close()
    # Tidak boleh ada berkas pendamping yang tertinggal di samping database.
    for suffix in ("-journal", "-wal", "-shm"):
        if Path(str(tmp_path) + suffix).exists():
            _remove_db_files(tmp_path)
            raise RuntimeError(f"berkas pendamping {suffix} tertinggal")
    return tmp_path


def write_json_tmp(path, data):
    path = Path(path)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    return path


def publish_pair(pairs):
    """Pasang beberapa (tmp, final) sekaligus dengan rollback.

    Berkas lama dipindah ke .bak lebih dulu. Bila ada langkah gagal, semua berkas lama
    dikembalikan dan berkas sementara dibersihkan, sehingga pasangan database+manifest yang
    lama tidak pernah berubah setengah-setengah. Catatan: dua os.replace tidak atomik bersama
    terhadap mati listrik; manifest memuat SHA-256 database untuk mendeteksi ketidakcocokan."""
    done = []        # (final, bak atau None)
    try:
        for tmp, final in pairs:
            final, bak = Path(final), None
            if final.exists():
                bak = final.with_name(final.name + ".bak")
                os.replace(str(final), str(bak))
            done.append((final, bak))
            os.replace(str(tmp), str(final))
    except BaseException:
        for final, bak in reversed(done):
            if bak is not None:
                os.replace(str(bak), str(final))
            elif final.exists():
                final.unlink()
        for tmp, _ in pairs:
            if Path(tmp).exists():
                Path(tmp).unlink()
        raise
    for _, bak in done:
        if bak is not None and bak.exists():
            bak.unlink()


# ------------------------------------------------------------------------- program

def parse_args(argv=None):
    ap = argparse.ArgumentParser(description="Bangun quran.db HifzMate dari dataset Tanzil + mapping.")
    ap.add_argument("--text", required=True, type=Path, help="berkas teks Tanzil (surah|ayat|teks)")
    ap.add_argument("--mapping", required=True, type=Path, help="CSV surah,ayat,juz,halaman")
    ap.add_argument("--self-test", action="store_true",
                    help="jalankan tes regresi bawaan (data sintetis) lalu keluar")
    ap.add_argument("--print-room-kotlin", action="store_true",
                    help="cetak dokumentasi Entity/Database/uji instrumentasi Room lalu keluar")
    ap.add_argument("--source-name", required=True)
    ap.add_argument("--source-url", required=True)
    ap.add_argument("--license", required=True)
    ap.add_argument("--version", required=True)
    ap.add_argument("--text-sha256", help="SHA-256 berkas teks dari PENERBIT. Opsional untuk uji, tetapi "
                                          "tanpa ini domain text_authenticity = UNVERIFIED sehingga "
                                          "hasil BUKAN rilis. Bila diberikan harus cocok")
    ap.add_argument("--mapping-source-name", required=True)
    ap.add_argument("--mapping-source-url", required=True)
    ap.add_argument("--mapping-license", required=True)
    ap.add_argument("--mapping-version", required=True)
    ap.add_argument("--juz-reference", type=Path,
                    help="CSV juz,surah,ayat (30 baris). WAJIB untuk database rilis.")
    ap.add_argument("--juz-reference-source-name")
    ap.add_argument("--juz-reference-source-url")
    ap.add_argument("--juz-reference-license")
    ap.add_argument("--juz-reference-version")
    ap.add_argument("--use-builtin-juz-unverified", action="store_true",
                    help="HANYA untuk uji: pakai tabel juz bawaan yang belum diverifikasi. "
                         "Hasil tidak akan pernah PASSED.")
    ap.add_argument("--page-reference", type=Path,
                    help="CSV halaman,surah,ayat (604 baris) dari sumber independen dari --mapping")
    ap.add_argument("--page-reference-source-name")
    ap.add_argument("--page-reference-source-url")
    ap.add_argument("--page-reference-license")
    ap.add_argument("--page-reference-version")
    ap.add_argument("--out", type=Path, default=Path("out"))
    ap.add_argument("--allow-partial", action="store_true",
                    help="HANYA untuk menguji skrip dengan data sebagian. Hasil: "
                         "quran_PARTIAL_TEST.db; JANGAN dimasukkan ke aplikasi.")
    a = ap.parse_args(argv)

    required = ["source_name", "source_url", "license", "version", "mapping_source_name",
                "mapping_source_url", "mapping_license", "mapping_version"]
    if a.juz_reference is not None:
        required += [f"juz_reference_{x}" for x in ("source_name", "source_url", "license", "version")]
        if a.use_builtin_juz_unverified:
            ap.error("--juz-reference dan --use-builtin-juz-unverified tidak boleh dipakai bersamaan")
    elif not a.use_builtin_juz_unverified:
        ap.error("--juz-reference wajib (database rilis butuh batas 30 juz dari sumber yang jelas). "
                 "Untuk uji saja, pakai --use-builtin-juz-unverified (hasil bukan rilis).")
    if a.page_reference is not None:
        required += [f"page_reference_{x}" for x in ("source_name", "source_url", "license", "version")]
    for name in required:
        v = getattr(a, name)
        if v is None or not str(v).strip():
            ap.error(f"--{name.replace('_', '-')} wajib dan tidak boleh kosong (jangan diisi asumsi)")
    if a.text_sha256 is not None:
        a.text_sha256 = a.text_sha256.strip().lower()
        if not re.fullmatch(r"[0-9a-f]{64}", a.text_sha256):
            ap.error("--text-sha256 harus 64 karakter heksadesimal")
    return a


OUTPUT_NAMES = {   # status keseluruhan -> (berkas db, berkas manifest)
    "PASSED": ("quran.db", "dataset_manifest.json"),
    "NOT_RELEASE_READY": ("quran_NOT_RELEASE.db", "dataset_manifest_NOT_RELEASE.json"),
    "PARTIAL_TEST_ONLY": ("quran_PARTIAL_TEST.db", "dataset_manifest_PARTIAL_TEST.json"),
}


def run(a):
    _selfcheck()
    if a.allow_partial:
        print("PERINGATAN: --allow-partial aktif. Ini mode UJI; hasilnya bukan database rilis.",
              file=sys.stderr)

    rows, text_problems = read_text(a.text)
    mapping, map_problems = read_mapping(a.mapping)
    text_meta = _meta(a.source_name, a.source_url, a.license, a.version, a.text)
    map_meta = _meta(a.mapping_source_name, a.mapping_source_url, a.mapping_license,
                     a.mapping_version, a.mapping)
    juz_starts, juz_info = load_juz_reference(a, map_meta)
    page_starts, page_info = load_page_reference(a, map_meta)

    report = validate(
        rows, mapping, juz_starts, page_starts,
        juz_external=juz_info["origin"] == "external",
        juz_independent=bool(juz_info.get("independent_of_mapping")),
        page_independent=bool(page_info.get("independent_of_mapping")),
        allow_partial=a.allow_partial)
    report.check(D_TEXT, "format_berkas_teks", text_problems)
    report.check(D_STRUCT, "format_csv_mapping", map_problems)
    check_text_authenticity(report, text_meta, a.text_sha256)

    if not report.ok:
        print("VALIDASI GAGAL (tidak ada berkas dibuat atau diubah):", file=sys.stderr)
        for e in report.errors:
            print(" -", e, file=sys.stderr)
        return 1

    statuses = {d: report.domain_status(d) for d in DOMAINS}
    if a.allow_partial:
        overall = "PARTIAL_TEST_ONLY"
    elif all(v == "PASSED" for v in statuses.values()):
        overall = "PASSED"
    else:
        overall = "NOT_RELEASE_READY"
    db_name, manifest_name = OUTPUT_NAMES[overall]

    a.out.mkdir(parents=True, exist_ok=True)
    db_final, mf_final = a.out / db_name, a.out / manifest_name
    db_tmp = a.out / (db_name + ".tmp")
    mf_tmp = a.out / (manifest_name + ".tmp")
    for stale in (mf_tmp,):
        if stale.exists():
            stale.unlink()

    try:
        build_database(rows, mapping, db_tmp)           # database lama belum disentuh
        manifest = {
            "manifest_version": 4,
            "script_revision": SCRIPT_REVISION,
            "text_dataset": text_meta,
            "mapping_dataset": dict(map_meta, semantics="halaman = halaman tempat ayat dimulai"),
            "juz_reference": juz_info,
            "page_reference": page_info,
            "surah_count_reference": "tabel bawaan skrip, dijaga total 6236; tidak dicocokkan "
                                     "dengan sumber eksternal",
            "database": {
                "file": db_name, "sha256": sha256_of(db_tmp), "schema_version": SCHEMA_VERSION,
                "room_schema_spec_check": "PASSED (terhadap ROOM_SCHEMA di skrip; BUKAN uji Room)",
                "room_compatibility": "NOT_TESTED_WITH_ROOM",
                "android_instrumented_test": "NOT_RUN",
                "room_note": "Kompatibilitas Room BELUM boleh dinyatakan lulus sebelum uji "
                             "instrumentasi Android dijalankan pada berkas ini. Entity Kotlin dan "
                             "contoh uji: jalankan skrip dengan --print-room-kotlin."},
            "surah_count": len({s for s, _, _ in rows}),
            "ayah_count": len(rows),
            "pages_mapped": len({mapping[(s, ay)][1] for s, ay, _ in rows}),
            "juz_mapped": len({mapping[(s, ay)][0] for s, ay, _ in rows}),
            "word_count_rule": "token dipisah spasi yang memuat huruf Arab (U+0621-063A, "
                               "0641-064A, 0671-06D3); waqaf/simbol/nomor berdiri sendiri dilewati; "
                               "teks tidak diubah",
            "built_at_utc": datetime.now(timezone.utc).isoformat(timespec="seconds"),
            "validation": {
                "overall_status": overall,
                "release_ready": overall == "PASSED",
                "release_ready_meaning": "hanya validasi DATA (lima domain PASSED); BUKAN klaim "
                                         "kompatibilitas Room, yang masih menunggu uji Android",
                "text_authenticity_verified_with_publisher": statuses[D_AUTH] == "PASSED",
                "reasons_not_release_ready": [] if overall == "PASSED" else report.not_ready_reasons(),
                "domains": {
                    D_STRUCT: {"status": statuses[D_STRUCT], "checks": report.checks[D_STRUCT]},
                    D_TEXT: {"status": statuses[D_TEXT], "checks": report.checks[D_TEXT],
                             "scope": "format saja; bukan bukti keaslian"},
                    D_AUTH: {"status": statuses[D_AUTH], "sha256_pin": text_meta["sha256_pin"],
                             "checks": report.checks[D_AUTH],
                             "explanations": report.notes[D_AUTH]},
                    D_JUZ: {"status": statuses[D_JUZ], "reference_origin": juz_info["origin"],
                            "reference_independent_of_mapping":
                                juz_info.get("independent_of_mapping"),
                            "checks": report.checks[D_JUZ],
                            "explanations": report.notes[D_JUZ]},
                    D_PAGE: {"status": statuses[D_PAGE],
                             "reference_independent_of_mapping":
                                 page_info.get("independent_of_mapping"),
                             "explanations": report.notes[D_PAGE],
                             "range_and_order": report.checks[D_PAGE].get("halaman_rentang_urutan"),
                             "position_verification":
                                 report.checks[D_PAGE].get("halaman_posisi_vs_referensi_independen"),
                             "reference_origin": page_info["origin"],
                             "checks": report.checks[D_PAGE]},
                },
                "warnings": list(report.warnings),
            },
        }
        if juz_info["origin"] == "external" and not juz_info["independent_of_mapping"]:
            manifest["validation"]["warnings"].append(
                "Referensi juz bersumber sama dengan mapping; perbandingan juz tidak independen.")
        if juz_info["origin"] == "builtin-unverified":
            manifest["validation"]["warnings"].append(
                "Awal 30 juz memakai tabel bawaan skrip yang belum diverifikasi independen.")
        write_json_tmp(mf_tmp, manifest)
        publish_pair([(db_tmp, db_final), (mf_tmp, mf_final)])
    except BaseException:
        for t in (db_tmp, mf_tmp):
            _remove_db_files(t) if t is db_tmp else (t.exists() and t.unlink())
        print("PEMBUATAN DATABASE GAGAL: database dan manifest sebelumnya tidak diubah; "
              "tidak ada manifest sukses yang ditulis.", file=sys.stderr)
        raise

    print(f"{overall}: {len(rows)} ayat, {manifest['surah_count']} surah -> {db_final}")
    for d in DOMAINS:
        print(f"  {d}: {statuses[d]}")
    if overall != "PASSED":
        print("  BUKAN rilis. Alasan:", file=sys.stderr)
        for reason in report.not_ready_reasons():
            print("   -", reason, file=sys.stderr)
    else:
        print("  Validasi DATA lulus. Kompatibilitas Room BELUM diuji: jalankan uji instrumentasi "
              "Android (lihat --print-room-kotlin) sebelum database dimasukkan ke aplikasi.")
    for w in manifest["validation"]["warnings"]:
        print("  catatan:", w)
    return 0 if overall == "PASSED" else 2


# ----------------------------------------------------------------------- tes regresi
# Dijalankan lewat:  python build_quran_db.py --self-test
# SEMUA data di bagian ini SINTETIS: teks "Arab" hanyalah huruf pengganti (BUKAN ayat), batas
# juz memakai tabel bawaan skrip sebagai bahan uji, batas halaman dibuat rumus. Metadata sumber
# memakai domain .invalid (dicadangkan, tidak pernah ada). Tes ini menguji LOGIKA skrip,
# bukan kebenaran data Al-Qur'an; kebenaran data tetap butuh dataset dan referensi asli.

DUMMY_TEXT = "ا ب"      # dua huruf pengganti; bukan potongan ayat mana pun


def _all_positions():
    return [(s, a) for s in range(1, EXPECTED_SURAH + 1) for a in range(1, SURAH_AYAH_COUNTS[s - 1] + 1)]


def _synthetic_page_starts(positions):
    """604 awal halaman sintetis (menaik ketat) dari seluruh 6236 posisi."""
    n = len(positions)
    return [positions[(i * n) // MAX_PAGE] for i in range(MAX_PAGE)]


def _write_csv(path, header, rows):
    path.write_text(header + "\n" + "\n".join(",".join(map(str, r)) for r in rows) + "\n",
                    encoding="utf-8")


def make_fixture(dirpath, full):
    """Tulis berkas uji. full=False: 7 ayat surah 1 (untuk --allow-partial); full=True: 6236 ayat."""
    d = Path(dirpath)
    positions = _all_positions() if full else _all_positions()[:7]
    page_starts = _synthetic_page_starts(_all_positions())
    text = d / "text.txt"
    text.write_text("# DATA UJI SINTETIS\n" + "\n".join(f"{s}|{a}|{DUMMY_TEXT}" for s, a in positions)
                    + "\n", encoding="utf-8")
    _write_csv(d / "mapping.csv", "surah,ayat,juz,halaman",
               [(s, a, bisect.bisect_right(BUILTIN_JUZ_STARTS, (s, a)),
                 bisect.bisect_right(page_starts, (s, a))) for s, a in positions])
    _write_csv(d / "juz_ref.csv", "juz,surah,ayat",
               [(j, s, a) for j, (s, a) in enumerate(BUILTIN_JUZ_STARTS, 1)])
    _write_csv(d / "page_ref.csv", "halaman,surah,ayat",
               [(p, s, a) for p, (s, a) in enumerate(page_starts, 1)])
    return {"text": text, "mapping": d / "mapping.csv", "juz_ref": d / "juz_ref.csv",
            "page_ref": d / "page_ref.csv"}


MAP_SRC = ("TEST-mapping-fixture", "https://example.invalid/mapping")


def build_argv(fx, out, *, partial=True, juz="independent", page="independent", pin=None):
    """juz: independent | same | same_url | builtin.  page: independent | same | none.
    pin: None | "match" | "mismatch"."""
    argv = ["--text", str(fx["text"]), "--mapping", str(fx["mapping"]),
            "--source-name", "TEST-text-fixture", "--source-url", "https://example.invalid/text",
            "--license", "TEST", "--version", "0",
            "--mapping-source-name", MAP_SRC[0], "--mapping-source-url", MAP_SRC[1],
            "--mapping-license", "TEST", "--mapping-version", "0", "--out", str(out)]
    if partial:
        argv.append("--allow-partial")
    if juz == "builtin":
        argv.append("--use-builtin-juz-unverified")
    else:
        name, url = {"independent": ("TEST-juz-fixture", "https://example.invalid/juz"),
                     "same": (MAP_SRC[0], "https://example.invalid/juz-other"),
                     "same_url": ("TEST-juz-other-name", MAP_SRC[1])}[juz]
        argv += ["--juz-reference", str(fx["juz_ref"]), "--juz-reference-source-name", name,
                 "--juz-reference-source-url", url, "--juz-reference-license", "TEST",
                 "--juz-reference-version", "0"]
    if page != "none":
        name, url = (("TEST-page-fixture", "https://example.invalid/page") if page == "independent"
                     else (MAP_SRC[0], "https://example.invalid/page-other"))
        argv += ["--page-reference", str(fx["page_ref"]), "--page-reference-source-name", name,
                 "--page-reference-source-url", url, "--page-reference-license", "TEST",
                 "--page-reference-version", "0"]
    if pin == "match":
        argv += ["--text-sha256", sha256_of(fx["text"])]
    elif pin == "mismatch":
        argv += ["--text-sha256", "0" * 64]
    return argv


def run_cli(argv, out):
    """Jalankan run(parse_args(argv)) dengan keluaran ditangkap. -> (kode, manifest atau None)."""
    with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
        code = run(parse_args(argv))
    manifests = sorted(Path(out).glob("dataset_manifest*.json"))
    manifest = json.loads(manifests[0].read_text(encoding="utf-8")) if manifests else None
    return code, manifest


def _dom(manifest, domain):
    return manifest["validation"]["domains"][domain]


class TestRevision4(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls._tmp = tempfile.TemporaryDirectory()
        base = Path(cls._tmp.name)
        (base / "partial").mkdir()
        (base / "full").mkdir()
        cls.partial = make_fixture(base / "partial", False)
        cls.full = make_fixture(base / "full", True)

    @classmethod
    def tearDownClass(cls):
        cls._tmp.cleanup()

    def setUp(self):
        self._out = tempfile.TemporaryDirectory()
        self.out = Path(self._out.name)

    def tearDown(self):
        self._out.cleanup()

    def go(self, fx=None, **kw):
        fx = fx or self.partial
        return run_cli(build_argv(fx, self.out, **kw), self.out)

    # ---- 1. referensi juz
    def test_juz_same_source_name_is_unverified(self):
        code, m = self.go(juz="same")
        self.assertEqual(code, 2)
        d = _dom(m, D_JUZ)
        self.assertEqual(d["status"], "UNVERIFIED")
        self.assertTrue(d["checks"]["juz_posisi_vs_referensi"].startswith("UNVERIFIED"))
        self.assertFalse(d["reference_independent_of_mapping"])
        self.assertIn("bersumber sama", d["explanations"]["juz_posisi_vs_referensi"])
        self.assertFalse(m["validation"]["release_ready"])

    def test_juz_same_source_url_only_is_unverified(self):
        code, m = self.go(juz="same_url")
        self.assertEqual(_dom(m, D_JUZ)["status"], "UNVERIFIED")

    def test_juz_independent_passes(self):
        code, m = self.go(juz="independent")
        d = _dom(m, D_JUZ)
        self.assertEqual(d["status"], "PASSED")
        self.assertTrue(d["reference_independent_of_mapping"])
        self.assertIn("independen", d["explanations"]["juz_posisi_vs_referensi"])

    def test_juz_builtin_never_passes(self):
        code, m = self.go(juz="builtin")
        self.assertEqual(_dom(m, D_JUZ)["status"], "UNVERIFIED")

    def test_juz_wrong_position_fails_even_with_independent_reference(self):
        rows = [(1, a, DUMMY_TEXT) for a in range(1, 8)]
        mapping = {(1, a): (2 if a == 3 else 1, 1) for a in range(1, 8)}      # juz salah di 1:3
        r = validate(rows, mapping, BUILTIN_JUZ_STARTS, None, juz_external=True,
                     juz_independent=True, allow_partial=True)
        self.assertEqual(r.checks[D_JUZ]["juz_posisi_vs_referensi"], "FAILED")
        self.assertFalse(r.ok)

    def test_validate_default_cannot_pass_juz_without_declared_independence(self):
        rows = [(1, a, DUMMY_TEXT) for a in range(1, 8)]
        mapping = {(1, a): (1, 1) for a in range(1, 8)}
        r = validate(rows, mapping, BUILTIN_JUZ_STARTS, None, allow_partial=True)
        self.assertTrue(r.checks[D_JUZ]["juz_posisi_vs_referensi"].startswith("UNVERIFIED"))

    # ---- 2. keaslian teks (SHA-256 penerbit)
    def test_pin_not_provided(self):
        code, m = self.go(pin=None)
        self.assertEqual(_dom(m, D_TEXT)["status"], "PASSED")             # format tetap lulus
        a = _dom(m, D_AUTH)
        self.assertEqual(a["status"], "UNVERIFIED")
        self.assertEqual(a["sha256_pin"], "NOT_PROVIDED")
        self.assertFalse(m["validation"]["text_authenticity_verified_with_publisher"])
        self.assertIn("TIDAK diverifikasi", a["explanations"]["sha256_berkas_vs_pin_penerbit"])

    def test_pin_matches(self):
        code, m = self.go(pin="match")
        a = _dom(m, D_AUTH)
        self.assertEqual((a["status"], a["sha256_pin"]), ("PASSED", "MATCHED"))
        self.assertTrue(m["validation"]["text_authenticity_verified_with_publisher"])

    def test_pin_mismatch_fails_and_touches_nothing(self):
        (self.out / "quran_PARTIAL_TEST.db").write_bytes(b"old-db")
        code, m = self.go(pin="mismatch")
        self.assertEqual(code, 1)
        self.assertEqual((self.out / "quran_PARTIAL_TEST.db").read_bytes(), b"old-db")
        self.assertEqual(sorted(p.name for p in self.out.iterdir()), ["quran_PARTIAL_TEST.db"])

    def test_pin_bad_format_rejected(self):
        argv = build_argv(self.partial, self.out) + ["--text-sha256", "xyz"]
        with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
            parse_args(argv)

    # ---- referensi halaman
    def test_page_same_source_is_unverified(self):
        code, m = self.go(page="same")
        d = _dom(m, D_PAGE)
        self.assertEqual(d["status"], "UNVERIFIED")
        self.assertFalse(d["reference_independent_of_mapping"])

    def test_page_independent_passes(self):
        code, m = self.go(page="independent")
        d = _dom(m, D_PAGE)
        self.assertEqual(d["status"], "PASSED")
        self.assertTrue(d["reference_independent_of_mapping"])

    def test_page_missing_reference_is_unverified(self):
        code, m = self.go(page="none")
        self.assertEqual(_dom(m, D_PAGE)["status"], "UNVERIFIED")

    def test_page_wrong_position_fails(self):
        rows = [(1, a, DUMMY_TEXT) for a in range(1, 8)]
        mapping = {(1, a): (1, a if a != 4 else 9) for a in range(1, 8)}     # halaman salah di 1:4
        ps = _synthetic_page_starts(_all_positions())
        r = validate(rows, mapping, BUILTIN_JUZ_STARTS, ps, juz_external=True, juz_independent=True,
                     page_independent=True, allow_partial=True)
        self.assertEqual(r.checks[D_PAGE]["halaman_posisi_vs_referensi_independen"], "FAILED")

    # ---- 3. skema Room
    def test_room_schema_ok_on_generated_db(self):
        rows = [(1, a, DUMMY_TEXT) for a in range(1, 4)]
        mapping = {(1, a): (1, 1) for a in range(1, 4)}
        db = build_database(rows, mapping, self.out / "t.db")
        conn = sqlite3.connect(str(db))
        try:
            self.assertEqual(verify_room_schema(conn), [])
            self.assertEqual(conn.execute("PRAGMA user_version").fetchone()[0], SCHEMA_VERSION)
            self.assertEqual(conn.execute("SELECT COUNT(*) FROM sqlite_master WHERE "
                                          "name='room_master_table'").fetchone()[0], 0)
        finally:
            conn.close()

    def test_room_schema_mismatch_is_detected(self):
        conn = sqlite3.connect(":memory:")
        conn.execute("CREATE TABLE quran_surah (id INTEGER NOT NULL, ayah_count TEXT NOT NULL, "
                     "PRIMARY KEY(id))")                                       # tipe salah
        conn.execute("CREATE TABLE quran_ayah (id INTEGER NOT NULL, surah_id INTEGER NOT NULL, "
                     "ayah_number INTEGER NOT NULL, text_uthmani TEXT NOT NULL, "
                     "word_count INTEGER NOT NULL, juz INTEGER NOT NULL, page INTEGER NOT NULL, "
                     "PRIMARY KEY(id))")                                       # tanpa FK dan indeks
        conn.execute("CREATE TABLE tabel_liar (x INTEGER)")                    # tabel tak terduga
        problems = verify_room_schema(conn)
        conn.close()
        joined = " | ".join(problems)
        self.assertIn("tabel tak terduga: tabel_liar", joined)
        self.assertIn("quran_surah: kolom", joined)
        self.assertIn("quran_ayah: foreign key", joined)
        self.assertIn("quran_ayah: indeks", joined)

    def test_build_with_nonconforming_schema_aborts_and_cleans_up(self):
        bad = [s for s in DDL_STATEMENTS if "index_quran_ayah_juz" not in s]
        (self.out / "quran_PARTIAL_TEST.db").write_bytes(b"old-db")
        argv = build_argv(self.partial, self.out)
        with mock.patch.dict(globals(), {"DDL_STATEMENTS": bad}), \
                contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            with self.assertRaises(RuntimeError) as cm:
                run(parse_args(argv))
        self.assertIn("skema tidak sesuai spesifikasi Room", str(cm.exception))
        self.assertEqual((self.out / "quran_PARTIAL_TEST.db").read_bytes(), b"old-db")
        self.assertEqual(sorted(p.name for p in self.out.iterdir()), ["quran_PARTIAL_TEST.db"])

    # ---- status keseluruhan, nama berkas, teks asli, dokumentasi
    def test_full_synthetic_all_independent_with_pin_is_passed(self):
        code, m = self.go(self.full, partial=False, pin="match")
        self.assertEqual(code, 0)
        self.assertEqual(m["validation"]["overall_status"], "PASSED")
        self.assertTrue(all(_dom(m, d)["status"] == "PASSED" for d in DOMAINS))
        self.assertTrue((self.out / "quran.db").exists())
        self.assertEqual(m["database"]["room_compatibility"], "NOT_TESTED_WITH_ROOM")
        self.assertEqual(m["database"]["android_instrumented_test"], "NOT_RUN")
        self.assertIn("BUKAN klaim kompatibilitas Room", m["validation"]["release_ready_meaning"])

    def test_full_synthetic_without_pin_is_not_release_ready(self):
        code, m = self.go(self.full, partial=False, pin=None)
        self.assertEqual(code, 2)
        self.assertEqual(m["validation"]["overall_status"], "NOT_RELEASE_READY")
        self.assertFalse(m["validation"]["release_ready"])
        self.assertTrue(any(D_AUTH in x for x in m["validation"]["reasons_not_release_ready"]))
        self.assertFalse((self.out / "quran.db").exists())
        self.assertTrue((self.out / "quran_NOT_RELEASE.db").exists())

    def test_full_synthetic_same_source_juz_or_page_is_not_release_ready(self):
        for kw in ({"juz": "same"}, {"page": "same"}):
            with self.subTest(kw=kw):
                code, m = self.go(self.full, partial=False, pin="match", **kw)
                self.assertEqual(code, 2)
                self.assertEqual(m["validation"]["overall_status"], "NOT_RELEASE_READY")

    def test_partial_mode_is_never_passed(self):
        code, m = self.go(pin="match")
        self.assertEqual(m["validation"]["overall_status"], "PARTIAL_TEST_ONLY")
        self.assertEqual(code, 2)
        self.assertTrue((self.out / "quran_PARTIAL_TEST.db").exists())

    def test_arabic_text_is_stored_unchanged(self):
        self.go(pin="match")
        conn = sqlite3.connect(str(self.out / "quran_PARTIAL_TEST.db"))
        try:
            stored = [r[0] for r in conn.execute("SELECT text_uthmani FROM quran_ayah ORDER BY id")]
        finally:
            conn.close()
        src = [ln.split("|", 2)[2] for ln in self.partial["text"].read_text(encoding="utf-8")
               .splitlines() if ln and not ln.startswith("#")]
        self.assertEqual(stored, src)

    def test_room_kotlin_doc_matches_schema_spec(self):
        doc = ROOM_KOTLIN_DOC
        for t, spec in ROOM_SCHEMA.items():
            self.assertIn(f'tableName = "{t}"', doc)
            for col in spec["columns"]:
                self.assertIn(f'name = "{col[0]}"', doc)
            for idx in spec["indices"]:
                self.assertIn(idx[0], doc)
        self.assertIn(f"version = {SCHEMA_VERSION}", doc)
        self.assertIn("createFromAsset", doc)
        self.assertIn("BELUM DIUJI", doc)


def run_self_tests():
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(TestRevision4)
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    return 0 if result.wasSuccessful() else 1


def main(argv=None):
    argv = sys.argv[1:] if argv is None else list(argv)
    if "--self-test" in argv:
        sys.exit(run_self_tests())
    if "--print-room-kotlin" in argv:
        print(ROOM_KOTLIN_DOC)
        sys.exit(0)
    a = parse_args(argv)
    try:
        sys.exit(run(a))
    except InputError as e:
        print("MASUKAN BERMASALAH:", e, file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()
