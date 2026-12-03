#!/usr/bin/env python3
"""
convert_tanzil_metadata.py (versi 1)
Mengonversi metadata Tanzil (quran-data.xml) menjadi tiga CSV untuk build_quran_db.py revisi 4
beserta laporan conversion_manifest.json.

KELUARAN (di --out)
  quran_mapping.csv   surah,ayat,juz,halaman        (6236 baris)
  juz_reference.csv   juz,surah,ayat                (30 baris)
  page_reference.csv  halaman,surah,ayat            (604 baris)
  conversion_manifest.json

CATATAN PENTING TENTANG SUMBER
  Ketiga CSV berasal dari SATU sumber (quran-data.xml Tanzil). Referensi juz/halaman TIDAK
  independen dari mapping. Hasil ini hanya bukti konsistensi internal; ia bukan verifikasi
  kebenaran batas juz/halaman dan bukan alasan menyatakan database siap rilis.

Skrip ini tidak mengubah quran-data.xml (hanya dibaca), tidak mengubah teks Arab, tidak
mengubah build_quran_db.py, dan tidak mengarang metadata. Bila ada struktur/atribut yang tidak
sesuai, proses berhenti dengan pesan galat dan TIDAK menerbitkan CSV/manifest baru.
Berkas keluaran lama dipulihkan bila penerbitan gagal di tengah jalan.

MODE
  --xml PATH --out DIR [--text PATH] [--source-url URL]   konversi
  --self-test                                              tes bawaan (XML SINTETIS)
KODE KELUAR  0 = sukses | 1 = gagal (keluaran lama tidak berubah)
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
import sys
import tempfile
import time
import unittest
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path

SCRIPT_VERSION = "1.0"
TARGET_BUILDER = "build_quran_db.py revisi 4"
EXPECTED_SURAH, EXPECTED_AYAH, EXPECTED_JUZ, EXPECTED_PAGE = 114, 6236, 30, 604
MAX_SHOWN = 10

MAPPING_HEADER = ("surah", "ayat", "juz", "halaman")
JUZ_HEADER = ("juz", "surah", "ayat")
PAGE_HEADER = ("halaman", "surah", "ayat")
OUT_FILES = ("quran_mapping.csv", "juz_reference.csv", "page_reference.csv",
             "conversion_manifest.json")


class ConversionError(Exception):
    """Galat yang pesannya aman ditampilkan apa adanya. `problems` = daftar rincian."""

    def __init__(self, message, problems=None):
        super().__init__(message)
        self.problems = list(problems or [])


# ------------------------------------------------------------------- pembacaan XML

def sha256_of(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def load_xml(path):
    """Baca XML apa adanya (read-only). Tolak DOCTYPE/ENTITY (tidak dibutuhkan; mencegah
    entity expansion). Mengembalikan (root, sha256)."""
    try:
        raw = Path(path).read_bytes()
    except FileNotFoundError:
        raise ConversionError(f"Berkas XML tidak ditemukan: {path}")
    if re.search(rb"<!\s*(DOCTYPE|ENTITY)", raw, re.IGNORECASE):
        raise ConversionError("XML memuat DOCTYPE/ENTITY; ditolak (tidak diharapkan pada metadata Tanzil).")
    try:
        root = ET.fromstring(raw)
    except ET.ParseError as e:
        raise ConversionError(f"XML rusak / tidak dapat diparse: {e}")
    return root, hashlib.sha256(raw).hexdigest()


def _int_attr(el, name, ctx, problems):
    v = el.get(name)
    if v is None:
        problems.append(f"{ctx}: atribut wajib '{name}' hilang")
        return None
    v = v.strip()
    if not re.fullmatch(r"\d+", v):
        problems.append(f"{ctx}: atribut '{name}'='{v}' bukan bilangan bulat tak-negatif")
        return None
    return int(v)


def extract(root):
    """Ekstrak sura/juz/page dari struktur XML aktual Tanzil.

    Struktur yang diperiksa pada berkas Anda:
      <sura index ayas start .../>   (start = offset global 0-based awal surah)
      <juz  index sura aya />        (awal juz sudah berupa pasangan surah+ayat)
      <page index sura aya />        (awal halaman sudah berupa pasangan surah+ayat)
    Mengembalikan (suras, juzs, pages, elemen_tak_dipakai, masalah)."""
    problems = []
    if root.tag != "quran":
        problems.append(f"elemen akar '{root.tag}', diharapkan 'quran'")
    containers = {}
    for cname, child in (("suras", "sura"), ("juzs", "juz"), ("pages", "page")):
        found = root.findall(cname)
        if len(found) != 1:
            problems.append(f"harus ada tepat satu <{cname}>, ditemukan {len(found)}")
            containers[cname] = []
            continue
        kids = list(found[0])
        for k in kids:
            if k.tag != child:
                problems.append(f"<{cname}> memuat elemen tak terduga <{k.tag}>")
        containers[cname] = [k for k in kids if k.tag == child]

    suras, juzs, pages = [], [], []
    for i, el in enumerate(containers["suras"], 1):
        ctx = f"<sura> ke-{i}"
        idx, ayas, start = (_int_attr(el, n, ctx, problems) for n in ("index", "ayas", "start"))
        suras.append((idx, ayas, start))
    for kind, lst, out in (("juz", containers["juzs"], juzs), ("page", containers["pages"], pages)):
        for i, el in enumerate(lst, 1):
            ctx = f"<{kind}> ke-{i}"
            out.append(tuple(_int_attr(el, n, ctx, problems) for n in ("index", "sura", "aya")))

    ignored = {}
    for child in root:
        if child.tag not in ("suras", "juzs", "pages"):
            ignored[child.tag] = len(list(child))
    return suras, juzs, pages, ignored, problems


# ------------------------------------------------------------------------ validasi

class Checks:
    def __init__(self):
        self.status, self.problems = {}, []

    def run(self, name, problems):
        if problems:
            self.status[name] = "FAILED"
            self.problems += [f"[{name}] {p}" for p in problems[:MAX_SHOWN]]
            if len(problems) > MAX_SHOWN:
                self.problems.append(f"[{name}] ... dan {len(problems) - MAX_SHOWN} masalah lain")
        else:
            self.status[name] = "PASSED"

    def skip(self, name, why):
        self.status[name] = f"SKIPPED ({why})"

    @property
    def failed(self):
        return bool(self.problems)


def validate_suras(suras, ck):
    """Mengembalikan daftar jumlah ayat per surah, atau None bila struktur surah tak valid."""
    p = []
    if len(suras) != EXPECTED_SURAH:
        p.append(f"jumlah surah {len(suras)}, seharusnya {EXPECTED_SURAH}")
    for pos, (idx, ayas, start) in enumerate(suras, 1):
        if idx != pos:
            p.append(f"surah urutan ke-{pos} berindeks {idx}; harus berurutan 1..{EXPECTED_SURAH}")
    ck.run("surah_jumlah_dan_urutan", p)
    p = []
    for idx, ayas, _ in suras:
        if ayas is None or ayas < 1:
            p.append(f"surah {idx}: ayas={ayas} tidak valid")
    ck.run("surah_jumlah_ayat_valid", p)
    if ck.status["surah_jumlah_dan_urutan"] != "PASSED" or ck.status["surah_jumlah_ayat_valid"] != "PASSED":
        ck.skip("surah_start_konsisten", "struktur surah tidak valid")
        ck.skip("total_ayat", "struktur surah tidak valid")
        return None
    p, cum = [], 0
    for idx, ayas, start in suras:
        if start != cum:
            p.append(f"surah {idx}: start={start}, seharusnya {cum} (jumlah ayat surah sebelumnya)")
        cum += ayas
    ck.run("surah_start_konsisten", p)
    ck.run("total_ayat", [] if cum == EXPECTED_AYAH else [f"total ayat {cum}, seharusnya {EXPECTED_AYAH}"])
    return [a for _, a, _ in suras]


def validate_boundaries(label, items, expected_n, ayah_counts, ck):
    """Validasi daftar batas (index, sura, aya). Mengembalikan posisi global 0-based per batas
    atau None bila tidak valid."""
    name = f"{label}_batas"
    p = []
    if len(items) != expected_n:
        p.append(f"jumlah batas {label} {len(items)}, seharusnya {expected_n}")
    for pos, (idx, s, a) in enumerate(items, 1):
        if idx != pos:
            p.append(f"{label} urutan ke-{pos} berindeks {idx}; harus berurutan 1..{expected_n}")
        if s is None or not 1 <= s <= EXPECTED_SURAH:
            p.append(f"{label} {idx}: surah {s} di luar 1-{EXPECTED_SURAH}")
        elif a is None or not 1 <= a <= ayah_counts[s - 1]:
            p.append(f"{label} {idx}: ayat {s}:{a} di luar 1-{ayah_counts[s - 1]}")
    ck.run(f"{name}_jumlah_indeks_rentang", p)
    if p:
        ck.skip(f"{name}_urutan_ketat", "batas tidak valid")
        ck.skip(f"{name}_awal_1_1", "batas tidak valid")
        return None
    cum = [0]
    for c in ayah_counts:
        cum.append(cum[-1] + c)
    pos = [cum[s - 1] + a - 1 for _, s, a in items]
    q = [f"{label} {items[i][0]} (posisi {pos[i]}) tidak setelah {label} {items[i - 1][0]} "
         f"(posisi {pos[i - 1]})" for i in range(1, len(pos)) if pos[i] <= pos[i - 1]]
    ck.run(f"{name}_urutan_ketat", q)
    ck.run(f"{name}_awal_1_1", [] if items[0][1:] == (1, 1) else
           [f"{label} 1 dimulai di {items[0][1]}:{items[0][2]}, seharusnya 1:1"])
    return None if q else pos


def build_rows(ayah_counts, juz_pos, page_pos):
    """Bangun semua baris mapping dengan posisi global (BUKAN pembagian merata).
    Dua metode independen di dalam skrip (bisect dan penyapuan berurutan) harus sepakat."""
    rows, g = [], 0
    ji = pi = 0                                    # penyapuan: indeks batas terakhir yang tercapai
    for s, n in enumerate(ayah_counts, 1):
        for a in range(1, n + 1):
            while ji + 1 < len(juz_pos) and juz_pos[ji + 1] <= g:
                ji += 1
            while pi + 1 < len(page_pos) and page_pos[pi + 1] <= g:
                pi += 1
            j = bisect.bisect_right(juz_pos, g)
            p = bisect.bisect_right(page_pos, g)
            if (j, p) != (ji + 1, pi + 1):
                raise ConversionError(f"Kesalahan internal: metode bisect dan penyapuan berbeda di {s}:{a}")
            rows.append((s, a, j, p))
            g += 1
    return rows


def validate_mapping(rows, ayah_counts, juz_items, page_items, ck):
    p = []
    if len(rows) != EXPECTED_AYAH:
        p.append(f"jumlah baris {len(rows)}, seharusnya {EXPECTED_AYAH}")
    keys = [(s, a) for s, a, _, _ in rows]
    if len(set(keys)) != len(keys):
        p.append("ada pasangan surah:ayat ganda")
    expected = [(s, a) for s, n in enumerate(ayah_counts, 1) for a in range(1, n + 1)]
    if keys != expected:
        p.append("urutan/isi pasangan surah:ayat tidak sama dengan 1..N tiap surah (ayat hilang/berlebih)")
    ck.run("mapping_lengkap_tanpa_duplikat", p)
    p = [f"{s}:{a} juz={j}" for s, a, j, _ in rows if not 1 <= j <= EXPECTED_JUZ]
    p += [f"{s}:{a} halaman={pg}" for s, a, _, pg in rows if not 1 <= pg <= EXPECTED_PAGE]
    ck.run("mapping_rentang_juz_halaman", p)
    p = []
    for i in range(1, len(rows)):
        if rows[i][2] < rows[i - 1][2] or rows[i][3] < rows[i - 1][3]:
            p.append(f"juz/halaman menurun di {rows[i][0]}:{rows[i][1]}")
    if {r[2] for r in rows} != set(range(1, EXPECTED_JUZ + 1)):
        p.append("tidak semua juz 1..30 terpakai")
    if {r[3] for r in rows} != set(range(1, EXPECTED_PAGE + 1)):
        p.append("tidak semua halaman 1..604 terpakai")
    ck.run("mapping_monoton_dan_mencakup_semua", p)
    # uji balik: ayat awal tiap juz/halaman harus dipetakan ke juz/halaman itu sendiri
    by_key = {(s, a): (j, pg) for s, a, j, pg in rows}
    p = []
    for idx, s, a in juz_items:
        if by_key.get((s, a), (None,))[0] != idx:
            p.append(f"awal juz {idx} ({s}:{a}) dipetakan ke juz {by_key.get((s, a), (None,))[0]}")
    for idx, s, a in page_items:
        if by_key.get((s, a), (None, None))[1] != idx:
            p.append(f"awal halaman {idx} ({s}:{a}) dipetakan ke halaman {by_key.get((s, a), (None, None))[1]}")
    ck.run("mapping_uji_balik_batas", p)


def read_text_counts(path):
    """Hitung ayat per surah dari berkas teks (read-only; isi Arab tidak disimpan)."""
    counts, problems = {}, []
    try:
        raw = Path(path).read_text(encoding="utf-8-sig")
    except FileNotFoundError:
        raise ConversionError(f"Berkas teks tidak ditemukan: {path}")
    except UnicodeDecodeError:
        raise ConversionError(f"Berkas teks bukan UTF-8 valid: {path}")
    last = {}
    for ln, line in enumerate(raw.splitlines(), 1):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|", 2)
        if len(parts) != 3 or not parts[0].isdigit() or not parts[1].isdigit():
            problems.append(f"baris {ln}: format bukan 'surah|ayat|teks'")
            continue
        s, a = int(parts[0]), int(parts[1])
        if a != last.get(s, 0) + 1:
            problems.append(f"baris {ln}: ayat {s}:{a} tidak berurutan")
        last[s] = a
        counts[s] = counts.get(s, 0) + 1
    return counts, problems


def check_text(ck, ayah_counts, text_path):
    if text_path is None:
        ck.skip("jumlah_ayat_cocok_dengan_teks", "--text tidak diberikan")
        return None
    counts, problems = read_text_counts(text_path)
    exp = {s: n for s, n in enumerate(ayah_counts, 1)}
    problems += [f"surah {s}: teks {counts.get(s, 0)} ayat, XML {n}" for s, n in exp.items()
                 if counts.get(s, 0) != n]
    problems += [f"surah {s} ada di teks tetapi tidak di XML" for s in counts if s not in exp]
    ck.run("jumlah_ayat_cocok_dengan_teks", problems)
    return sha256_of(text_path)


# ---------------------------------------------------------------------- penulisan

def write_csv(path, header, rows):
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(header)
        w.writerows(rows)


def reread_csv(path, header):
    """Baca balik CSV seperti parser build_quran_db.py (header di-strip, nilai int)."""
    with open(path, encoding="utf-8-sig", newline="") as f:
        rd = csv.DictReader(f)
        got = tuple(h.strip() for h in (rd.fieldnames or []))
        if got != tuple(header):
            raise ConversionError(f"{Path(path).name}: header {got} != {tuple(header)}")
        return [tuple(int(str(r[c]).strip()) for c in header) for r in rd]


def publish_all(pairs):
    """Pasang (tmp, final) satu per satu; lama dipindah ke .bak dan dipulihkan bila gagal."""
    done = []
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

def convert(xml_path, out_dir, text_path=None, source_url=None):
    t0, started = time.monotonic(), datetime.now(timezone.utc)
    root, xml_sha = load_xml(xml_path)
    suras, juzs, pages, ignored, problems = extract(root)
    if problems:
        raise ConversionError("Struktur/atribut XML tidak sesuai harapan", problems)

    ck = Checks()
    ck.status["struktur_xml_dan_atribut_wajib"] = "PASSED"
    ayah_counts = validate_suras(suras, ck)
    juz_pos = page_pos = None
    if ayah_counts is None:
        for lbl in ("juz", "halaman"):
            ck.skip(f"{lbl}_batas", "struktur surah tidak valid")
    else:
        juz_pos = validate_boundaries("juz", juzs, EXPECTED_JUZ, ayah_counts, ck)
        page_pos = validate_boundaries("halaman", pages, EXPECTED_PAGE, ayah_counts, ck)
    text_sha = check_text(ck, ayah_counts, text_path) if ayah_counts else None
    if ck.failed or juz_pos is None or page_pos is None:
        raise ConversionError("Validasi metadata gagal; tidak ada CSV/manifest diterbitkan", ck.problems)

    rows = build_rows(ayah_counts, juz_pos, page_pos)
    validate_mapping(rows, ayah_counts, juzs, pages, ck)
    if ck.failed:
        raise ConversionError("Validasi mapping gagal; tidak ada CSV/manifest diterbitkan", ck.problems)

    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    tmps = {n: out / (n + ".tmp") for n in OUT_FILES}
    for t in tmps.values():
        if t.exists():
            t.unlink()
    try:
        write_csv(tmps["quran_mapping.csv"], MAPPING_HEADER, rows)
        write_csv(tmps["juz_reference.csv"], JUZ_HEADER, [(i, s, a) for i, s, a in juzs])
        write_csv(tmps["page_reference.csv"], PAGE_HEADER, [(i, s, a) for i, s, a in pages])
        # baca balik dari disk: yang divalidasi adalah berkas yang benar-benar diterbitkan
        if reread_csv(tmps["quran_mapping.csv"], MAPPING_HEADER) != rows:
            raise ConversionError("Baca-balik quran_mapping.csv tidak sama dengan data")
        if reread_csv(tmps["juz_reference.csv"], JUZ_HEADER) != [tuple(j) for j in juzs]:
            raise ConversionError("Baca-balik juz_reference.csv tidak sama dengan data")
        if reread_csv(tmps["page_reference.csv"], PAGE_HEADER) != [tuple(p) for p in pages]:
            raise ConversionError("Baca-balik page_reference.csv tidak sama dengan data")
        ck.status["csv_baca_balik_sama_dengan_data"] = "PASSED"

        finished = datetime.now(timezone.utc)
        attrs = dict(root.attrib)
        manifest = {
            "converter": {"script": "convert_tanzil_metadata.py", "version": SCRIPT_VERSION,
                          "target_consumer": TARGET_BUILDER},
            "source": {
                "name": "Tanzil Project - quran-data.xml",
                "url": source_url if source_url else "NOT_PROVIDED (isi lewat --source-url)",
                "file": Path(xml_path).name, "sha256": xml_sha,
                "xml_root_attributes": attrs,
                "license_per_xml": attrs.get("license", "NOT_STATED_IN_XML"),
                "copyright_per_xml": attrs.get("copyright", "NOT_STATED_IN_XML"),
                "version_per_xml": attrs.get("version", "NOT_STATED_IN_XML"),
                "elements_not_used_by_converter": ignored},
            "text_cross_check_file": ({"file": Path(text_path).name, "sha256": text_sha}
                                      if text_path else None),
            "processing": {"started_utc": started.isoformat(timespec="seconds"),
                           "finished_utc": finished.isoformat(timespec="seconds"),
                           "duration_seconds": round(time.monotonic() - t0, 3)},
            "outputs": {
                "quran_mapping.csv": {"rows": len(rows), "header": list(MAPPING_HEADER),
                                      "sha256": sha256_of(tmps["quran_mapping.csv"])},
                "juz_reference.csv": {"rows": len(juzs), "header": list(JUZ_HEADER),
                                      "sha256": sha256_of(tmps["juz_reference.csv"])},
                "page_reference.csv": {"rows": len(pages), "header": list(PAGE_HEADER),
                                       "sha256": sha256_of(tmps["page_reference.csv"])}},
            "validation": {
                "internal_consistency": "PASSED",
                "checks": ck.status,
                "independent_verification": "NOT_PERFORMED",
                "juz_and_page_reference_origin": "Tanzil quran-data.xml (SAMA dengan sumber mapping)",
                "juz_and_page_reference_independent_of_mapping": False,
                "release_ready": False,
                "intended_use": "uji konsistensi internal dan pembuatan database awal saja",
                "notes": [
                    "Lolos validasi internal bukan bukti bahwa batas juz/halaman Tanzil benar.",
                    "build_quran_db.py akan menandai posisi juz/halaman UNVERIFIED bila ketiga CSV "
                    "dinyatakan bersumber sama; itu perilaku yang benar.",
                    "Untuk rilis, bandingkan dengan sumber independen (mis. mushaf cetak/ data lain) "
                    "dan isi --page-reference/--juz-reference dengan sumber itu."]},
            "suggested_build_args_for_consumer": {
                "--mapping": "quran_mapping.csv",
                "--mapping-source-name": "Tanzil Project quran-data.xml (diturunkan oleh converter)",
                "--juz-reference": "juz_reference.csv",
                "--page-reference": "page_reference.csv",
                "--juz-reference-source-name / --page-reference-source-name":
                    "isi jujur: sumbernya Tanzil quran-data.xml yang sama",
                "--license / --*-license": attrs.get("license", "isi sesuai sumber"),
                "--*-version": attrs.get("version", "isi sesuai sumber")},
        }
        tmps["conversion_manifest.json"].write_text(
            json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
        publish_all([(tmps[n], out / n) for n in OUT_FILES])   # manifest terakhir
    except BaseException:
        for t in tmps.values():
            if t.exists():
                t.unlink()
        raise
    return manifest


def parse_args(argv=None):
    ap = argparse.ArgumentParser(description="Konversi quran-data.xml (Tanzil) -> CSV untuk build_quran_db.py")
    ap.add_argument("--xml", type=Path)
    ap.add_argument("--out", type=Path, default=Path("output"))
    ap.add_argument("--text", type=Path, help="opsional: quran-uthmani.txt untuk cek jumlah ayat per surah")
    ap.add_argument("--source-url", help="URL sumber Tanzil yang Anda gunakan (dicatat di manifest)")
    ap.add_argument("--self-test", action="store_true", help="jalankan tes bawaan (XML sintetis)")
    a = ap.parse_args(argv)
    if not a.self_test and a.xml is None:
        ap.error("--xml wajib (atau gunakan --self-test)")
    return a


def main(argv=None):
    a = parse_args(argv)
    if a.self_test:
        sys.exit(run_self_tests())
    try:
        m = convert(a.xml, a.out, a.text, a.source_url)
    except ConversionError as e:
        print("GAGAL:", e, file=sys.stderr)
        for p in e.problems:
            print(" -", p, file=sys.stderr)
        print("Keluaran lama (bila ada) tidak diubah.", file=sys.stderr)
        sys.exit(1)
    o = m["outputs"]
    print(f"OK: mapping {o['quran_mapping.csv']['rows']} baris, juz {o['juz_reference.csv']['rows']}, "
          f"halaman {o['page_reference.csv']['rows']} -> {a.out}")
    print("Konsistensi internal: PASSED | Verifikasi independen: NOT_PERFORMED | release_ready: False")
    sys.exit(0)


# ============================================================ SELF-TEST (data SINTETIS)
# XML sintetis: bukan data Tanzil dan bukan ayat Al-Qur'an. Jumlah ayat per surah, batas juz,
# dan batas halaman dibuat dari rumus agar memenuhi angka total (114/6236/30/604).

def synth_counts():
    return [55 if i < 80 else 54 for i in range(EXPECTED_SURAH)]        # jumlah 6236


def _global_to_pair(counts, g):
    for s, n in enumerate(counts, 1):
        if g < n:
            return s, g + 1
        g -= n
    raise ValueError(g)


def synth_xml(*, counts=None, juz_starts=None, page_starts=None, mutate=None):
    """Kembalikan teks XML sintetis. `mutate(dict)` boleh mengubah struktur sebelum ditulis."""
    counts = counts or synth_counts()
    juz_g = juz_starts if juz_starts is not None else [i * 200 for i in range(EXPECTED_JUZ)]
    page_g = page_starts if page_starts is not None else [i * 10 for i in range(EXPECTED_PAGE)]
    cum, c = [], 0
    for n in counts:
        cum.append(c)
        c += n
    d = {"suras": [dict(index=str(i + 1), ayas=str(n), start=str(cum[i])) for i, n in enumerate(counts)],
         "juzs": [dict(zip(("index", "sura", "aya"), (str(i + 1), *map(str, _global_to_pair(counts, g)))))
                  for i, g in enumerate(juz_g)],
         "pages": [dict(zip(("index", "sura", "aya"), (str(i + 1), *map(str, _global_to_pair(counts, g)))))
                   for i, g in enumerate(page_g)],
         "extra": ['<ruku index="1" sura="1" aya="1" />']}
    if mutate:
        mutate(d)

    def els(tag, items):
        return "".join("<%s %s />" % (tag, " ".join(f'{k}="{v}"' for k, v in it.items())) for it in items)
    return ('<?xml version="1.0" encoding="utf-8" ?>\n'
            '<quran type="metadata" version="0.0-synthetic" copyright="SYNTHETIC" license="test">'
            f'<suras>{els("sura", d["suras"])}</suras><juzs>{els("juz", d["juzs"])}</juzs>'
            f'<pages>{els("page", d["pages"])}</pages><rukus>{"".join(d["extra"])}</rukus></quran>')


class TestConverter(unittest.TestCase):
    def setUp(self):
        self._td = tempfile.TemporaryDirectory()
        self.tmp = Path(self._td.name)
        self.out = self.tmp / "out"

    def tearDown(self):
        self._td.cleanup()

    def xml(self, text, name="data.xml"):
        p = self.tmp / name
        p.write_text(text, encoding="utf-8")
        return p

    def ok(self, **kw):
        return convert(self.xml(synth_xml(**kw)), self.out)

    def fails(self, text=None, contains=None, **kw):
        p = self.xml(text if text is not None else synth_xml(**kw))
        with self.assertRaises(ConversionError) as cm:
            convert(p, self.out)
        blob = str(cm.exception) + " " + " ".join(cm.exception.problems)
        if contains:
            self.assertIn(contains, blob)
        self.assertFalse(any((self.out / n).exists() for n in OUT_FILES), "keluaran terbit padahal gagal")
        self.assertEqual([f.name for f in self.out.glob("*")] if self.out.exists() else [], [])
        return blob

    # --- XML valid dan hasilnya
    def test_valid_xml_complete_mapping(self):
        m = self.ok()
        rows = reread_csv(self.out / "quran_mapping.csv", MAPPING_HEADER)
        self.assertEqual(len(rows), EXPECTED_AYAH)
        self.assertEqual(len({(s, a) for s, a, _, _ in rows}), EXPECTED_AYAH)
        self.assertEqual({r[2] for r in rows}, set(range(1, 31)))
        self.assertEqual({r[3] for r in rows}, set(range(1, 605)))
        self.assertEqual(len(reread_csv(self.out / "juz_reference.csv", JUZ_HEADER)), 30)
        self.assertEqual(len(reread_csv(self.out / "page_reference.csv", PAGE_HEADER)), 604)
        self.assertEqual(m["outputs"]["quran_mapping.csv"]["rows"], EXPECTED_AYAH)

    def test_mapping_uses_boundaries_not_even_split(self):
        # juz 2 sengaja dimulai di posisi global 777 (bukan kelipatan rata)
        starts = [0, 777] + [777 + i * 190 for i in range(1, 29)]
        self.ok(juz_starts=starts)
        rows = {(s, a): (j, p) for s, a, j, p in reread_csv(self.out / "quran_mapping.csv", MAPPING_HEADER)}
        before, at = _global_to_pair(synth_counts(), 776), _global_to_pair(synth_counts(), 777)
        self.assertEqual(rows[before][0], 1)
        self.assertEqual(rows[at][0], 2)

    def test_csv_headers_exact_lf_utf8_no_bom(self):
        self.ok()
        for n, h in (("quran_mapping.csv", "surah,ayat,juz,halaman"), ("juz_reference.csv", "juz,surah,ayat"),
                     ("page_reference.csv", "halaman,surah,ayat")):
            raw = (self.out / n).read_bytes()
            self.assertTrue(raw.startswith(h.encode() + b"\n"))
            self.assertNotIn(b"\r", raw)

    def test_manifest_content(self):
        p = self.xml(synth_xml())
        m = convert(p, self.out, source_url="https://example.invalid/synthetic")
        disk = json.loads((self.out / "conversion_manifest.json").read_text(encoding="utf-8"))
        self.assertEqual(disk["source"]["sha256"], hashlib.sha256(p.read_bytes()).hexdigest())
        self.assertEqual(disk["validation"]["release_ready"], False)
        self.assertEqual(disk["validation"]["independent_verification"], "NOT_PERFORMED")
        self.assertFalse(disk["validation"]["juz_and_page_reference_independent_of_mapping"])
        self.assertEqual(disk["converter"]["version"], SCRIPT_VERSION)
        for n in ("quran_mapping.csv", "juz_reference.csv", "page_reference.csv"):
            self.assertEqual(disk["outputs"][n]["sha256"], sha256_of(self.out / n))
        self.assertIn("started_utc", disk["processing"])
        self.assertEqual(m["source"]["url"], "https://example.invalid/synthetic")
        self.assertEqual(disk["source"]["elements_not_used_by_converter"], {"rukus": 1})

    def test_source_xml_not_modified(self):
        p = self.xml(synth_xml())
        before = p.read_bytes()
        convert(p, self.out)
        self.assertEqual(p.read_bytes(), before)

    # --- XML rusak / atribut / struktur
    def test_malformed_xml(self):
        self.fails(text="<quran><suras></quran>", contains="tidak dapat diparse")

    def test_doctype_rejected(self):
        self.fails(text='<!DOCTYPE x [<!ENTITY a "b">]><quran/>', contains="DOCTYPE")

    def test_missing_file(self):
        with self.assertRaises(ConversionError):
            convert(self.tmp / "tidak_ada.xml", self.out)

    def test_missing_required_attributes(self):
        for kind, attr in (("suras", "ayas"), ("suras", "start"), ("juzs", "aya"), ("pages", "sura"),
                           ("pages", "index")):
            with self.subTest(kind=kind, attr=attr):
                self.fails(mutate=lambda d, k=kind, at=attr: d[k][3].pop(at), contains=f"'{attr}' hilang")

    def test_non_integer_attribute(self):
        self.fails(mutate=lambda d: d["juzs"][4].update(aya="x7"), contains="bukan bilangan bulat")

    def test_unexpected_child_element(self):
        t = synth_xml().replace("</juzs>", "<hizb index=\"1\" /></juzs>")
        self.fails(text=t, contains="elemen tak terduga")

    def test_wrong_root_and_missing_container(self):
        self.fails(text=synth_xml().replace("<pages>", "<pagez>").replace("</pages>", "</pagez>"),
                   contains="tepat satu <pages>")

    # --- jumlah dan konsistensi
    def test_wrong_surah_count(self):
        self.fails(mutate=lambda d: d["suras"].pop(), contains="jumlah surah 113")

    def test_surah_index_out_of_order(self):
        self.fails(mutate=lambda d: d["suras"][10].update(index="99"), contains="harus berurutan")

    def test_total_ayah_wrong(self):
        c = synth_counts()
        c[5] += 1
        self.fails(counts=c, contains="total ayat 6237")

    def test_surah_start_inconsistent(self):
        self.fails(mutate=lambda d: d["suras"][7].update(start="1"), contains="start=1")

    def test_wrong_juz_count(self):
        for n in (29, 31):
            with self.subTest(n=n):
                self.fails(juz_starts=[i * 150 for i in range(n)], contains=f"jumlah batas juz {n}")

    def test_wrong_page_count(self):
        for n in (603, 605):
            with self.subTest(n=n):
                self.fails(page_starts=[i * 10 for i in range(n)], contains=f"jumlah batas halaman {n}")

    def test_juz_not_increasing(self):
        s = [i * 200 for i in range(30)]
        s[9], s[10] = s[10], s[9]
        self.fails(juz_starts=s, contains="tidak setelah juz")

    def test_juz_duplicate_position(self):
        s = [i * 200 for i in range(30)]
        s[5] = s[4]
        self.fails(juz_starts=s, contains="tidak setelah juz")

    def test_page_not_increasing(self):
        s = [i * 10 for i in range(604)]
        s[100] = s[99]
        self.fails(page_starts=s, contains="tidak setelah halaman")

    def test_first_juz_not_1_1(self):
        s = [5 + i * 200 for i in range(30)]
        self.fails(juz_starts=s, contains="seharusnya 1:1")

    def test_first_page_not_1_1(self):
        s = [3 + i * 10 for i in range(604)]
        self.fails(page_starts=s, contains="seharusnya 1:1")

    def test_ayah_out_of_range(self):
        self.fails(mutate=lambda d: d["pages"][50].update(aya="999"), contains="di luar 1-")
        self.fails(mutate=lambda d: d["juzs"][5].update(aya="0"), contains="di luar 1-")
        self.fails(mutate=lambda d: d["juzs"][5].update(sura="115"), contains="surah 115 di luar")

    def test_index_gap_in_pages(self):
        self.fails(mutate=lambda d: d["pages"][20].update(index="22"), contains="harus berurutan")

    # --- lintas-cek teks (sintetis)
    def test_text_cross_check(self):
        c = synth_counts()
        lines = [f"{s}|{a}|x" for s, n in enumerate(c, 1) for a in range(1, n + 1)]
        good = self.tmp / "t.txt"
        good.write_text("\n".join(lines), encoding="utf-8")
        m = convert(self.xml(synth_xml()), self.out, text_path=good)
        self.assertEqual(m["validation"]["checks"]["jumlah_ayat_cocok_dengan_teks"], "PASSED")
        bad = self.tmp / "t2.txt"
        bad.write_text("\n".join(lines[:-1]), encoding="utf-8")
        with self.assertRaises(ConversionError) as cm:
            convert(self.xml(synth_xml()), self.tmp / "out2", text_path=bad)
        self.assertIn("surah 114", " ".join(cm.exception.problems))

    def test_text_check_skipped_is_reported(self):
        m = self.ok()
        self.assertTrue(m["validation"]["checks"]["jumlah_ayat_cocok_dengan_teks"].startswith("SKIPPED"))

    # --- integritas keluaran lama
    def _seed_old(self):
        self.out.mkdir(parents=True)
        old = {n: f"LAMA-{n}".encode() for n in OUT_FILES}
        for n, b in old.items():
            (self.out / n).write_bytes(b)
        return old

    def _assert_old(self, old):
        for n, b in old.items():
            self.assertEqual((self.out / n).read_bytes(), b, n)
        self.assertEqual(sorted(f.name for f in self.out.glob("*")), sorted(old))

    def test_validation_failure_keeps_old_outputs(self):
        old = self._seed_old()
        with self.assertRaises(ConversionError):
            convert(self.xml(synth_xml(juz_starts=[i * 150 for i in range(29)])), self.out)
        self._assert_old(old)

    def test_publish_failure_restores_old_outputs(self):
        old = self._seed_old()
        real = os.replace

        def flaky(src, dst):
            if str(dst).endswith("conversion_manifest.json") and str(src).endswith(".tmp"):
                raise OSError("simulasi gagal saat menerbitkan manifest")
            return real(src, dst)
        os.replace = flaky
        try:
            with self.assertRaises(OSError):
                convert(self.xml(synth_xml()), self.out)
        finally:
            os.replace = real
        self._assert_old(old)

    def test_write_failure_keeps_old_outputs_and_no_tmp(self):
        old = self._seed_old()
        real = globals()["write_csv"]

        def boom(path, header, rows):
            real(path, header, rows)
            if header == PAGE_HEADER:
                raise OSError("simulasi disk penuh")
        globals()["write_csv"] = boom
        try:
            with self.assertRaises(OSError):
                convert(self.xml(synth_xml()), self.out)
        finally:
            globals()["write_csv"] = real
        self._assert_old(old)

    def test_cli_exit_codes(self):
        p = self.xml(synth_xml())
        with contextlib.redirect_stdout(io.StringIO()), self.assertRaises(SystemExit) as cm:
            main(["--xml", str(p), "--out", str(self.out)])
        self.assertEqual(cm.exception.code, 0)
        bad = self.xml("<quran>", name="bad.xml")
        with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit) as cm:
            main(["--xml", str(bad), "--out", str(self.tmp / "o2")])
        self.assertEqual(cm.exception.code, 1)


def run_self_tests():
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(TestConverter)
    res = unittest.TextTestRunner(verbosity=2, stream=sys.stdout).run(suite)
    return 0 if res.wasSuccessful() else 1


if __name__ == "__main__":
    main()
