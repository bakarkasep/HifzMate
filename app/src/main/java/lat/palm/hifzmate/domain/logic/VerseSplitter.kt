package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.Verse
import lat.palm.hifzmate.domain.model.Segment
import kotlin.math.abs

fun splitVerses(
    verses: List<Verse>,
    sessions: Int
): List<Segment> {

    val n = verses.size

    require(n >= 1) {
        "Materi kosong"
    }

    require(sessions in 1..n) {
        "sessions harus 1..n (n=$n, sessions=$sessions)"
    }

    // Menghitung bobot kumulatif
    val prefix = IntArray(n + 1)

    for (i in 0 until n) {
        prefix[i + 1] = prefix[i] + verses[i].weight
    }

    val total = prefix[n].toDouble()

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

        result += Segment(
            firstId = verses[start].id,
            lastId = verses[end - 1].id,
            weight = prefix[end] - prefix[start]
        )

        start = end
    }

    return result
}