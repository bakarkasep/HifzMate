package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.Verse
import lat.palm.hifzmate.domain.model.Segment
import kotlin.math.abs

/** Toleransi menyesuaikan batas sesi ke akhir halaman: 25% bobot sesi ideal. */
const val PAGE_SNAP_TOLERANCE = 0.25

/**
 * Membagi [verses] menjadi [sessions] potongan berurutan.
 *
 * Batas sesi mengikuti bobot kumulatif ideal. Bila nomor halaman semua ayat
 * diketahui, batas digeser ke akhir halaman terdekat selama jaraknya tidak lebih
 * dari [PAGE_SNAP_TOLERANCE] x bobot sesi ideal. Sesi tidak pernah memotong ayat
 * dan tiap sesi minimal satu ayat.
 *
 * [pageWordTotals] adalah total kata tiap halaman Mushaf (utuh) untuk menghitung
 * `estimatedPages`. Bila halaman tidak ada di peta, totalnya dihitung dari
 * [verses] saja.
 */
fun splitVerses(
    verses: List<Verse>,
    sessions: Int,
    pageWordTotals: Map<Int, Int> = emptyMap()
): List<Segment> {

    val n = verses.size

    require(n >= 1) {
        "Materi kosong"
    }

    require(sessions in 1..n) {
        "sessions harus 1..n (n=$n, sessions=$sessions)"
    }

    // Menghitung bobot kumulatif
    val prefix = DoubleArray(n + 1)

    for (i in 0 until n) {
        prefix[i + 1] = prefix[i] + verses[i].weight
    }

    val total = prefix[n]

    val pagesKnown = verses.all { it.page > 0 }

    val tolerance = total / sessions * PAGE_SNAP_TOLERANCE

    val pageSums: Map<Int, Double> = verses
        .groupBy { it.page }
        .mapValues { (_, list) -> list.sumOf { it.weight } }

    val result = ArrayList<Segment>(sessions)

    var start = 0

    for (k in 1..sessions) {

        val end: Int

        if (k == sessions) {

            // Sesi terakhir menampung seluruh sisa ayat
            end = n

        } else {

            // Target bobot kumulatif ideal
            val target = total * k / sessions

            // Sisakan minimal satu ayat untuk sesi berikutnya
            val maxEnd = n - (sessions - k)

            val snapped = if (pagesKnown) {
                nearestPageBoundary(
                    verses, prefix, start, maxEnd, target, tolerance
                )
            } else {
                null
            }

            if (snapped != null) {

                end = snapped

            } else {

                var e = start + 1

                // Mencari batas terdekat dengan target
                while (
                    e < maxEnd &&
                    abs(prefix[e + 1] - target) <=
                    abs(prefix[e] - target)
                ) {
                    e++
                }

                end = e
            }
        }

        result += Segment(
            firstId = verses[start].id,
            lastId = verses[end - 1].id,
            weight = prefix[end] - prefix[start],
            estimatedPages = if (pagesKnown) {
                estimatePages(verses, start, end, pageWordTotals, pageSums)
            } else {
                0.0
            }
        )

        start = end
    }

    return result
}

/**
 * Mencari batas (indeks akhir eksklusif) pada pergantian halaman yang paling dekat
 * dengan [target] dan berada dalam [tolerance]; null bila tidak ada.
 */
private fun nearestPageBoundary(
    verses: List<Verse>,
    prefix: DoubleArray,
    start: Int,
    maxEnd: Int,
    target: Double,
    tolerance: Double
): Int? {

    var best: Int? = null
    var bestDistance = Double.MAX_VALUE

    for (e in (start + 1)..maxEnd) {

        // e < n selalu benar: maxEnd <= n - 1 untuk batas antar-sesi
        if (verses[e - 1].page == verses[e].page) {
            continue
        }

        val distance = abs(prefix[e] - target)

        if (distance <= tolerance && distance < bestDistance) {
            best = e
            bestDistance = distance
        }
    }

    return best
}

/**
 * Perkiraan beban sesi dalam halaman: jumlah dari (kata sesi pada halaman itu /
 * total kata halaman itu).
 */
private fun estimatePages(
    verses: List<Verse>,
    from: Int,
    to: Int,
    pageWordTotals: Map<Int, Int>,
    pageSums: Map<Int, Double>
): Double {

    val inSession = HashMap<Int, Double>()

    for (i in from until to) {
        val v = verses[i]
        inSession[v.page] = (inSession[v.page] ?: 0.0) + v.weight
    }

    var pages = 0.0

    for ((page, words) in inSession) {

        val pageTotal = pageWordTotals[page]
            ?.toDouble()
            ?: pageSums[page]
            ?: 0.0

        if (pageTotal > 0.0) {
            pages += (words / pageTotal).coerceAtMost(1.0)
        }
    }

    return pages
}
