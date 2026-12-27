package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.Verse
import lat.palm.hifzmate.domain.model.Segment
import lat.palm.hifzmate.domain.model.PlanWarning
import lat.palm.hifzmate.domain.model.PlanWarningType
import kotlin.math.ceil

object RealismChecker {

    /** Batas beban sesi (halaman Mushaf). */
    const val HEAVY_PAGES = 1.0
    const val VERY_HEAVY_PAGES = 2.0

    private const val EPS = 1e-6

    fun check(
        remaining: List<Verse>,
        availableSlotCount: Int,
        segments: List<Segment>,
        capacity: Double?
    ): List<PlanWarning> {

        val warnings = ArrayList<PlanWarning>()

        val n = remaining.size

        // Peringatan apabila slot melebihi jumlah ayat
        if (availableSlotCount > n) {

            warnings += PlanWarning(
                type = PlanWarningType.TOO_MANY_SLOTS
            )
        }

        // Pemeriksaan kapasitas pengguna
        if (capacity != null) {

            val sp = segments.size

            val t = remaining.sumOf {
                it.weight
            } / sp

            // Beban rata-rata melebihi kapasitas
            if (t > capacity) {

                warnings += PlanWarning(
                    type = PlanWarningType.AVERAGE_OVER_CAPACITY,
                    observedWeight = ceil(t),
                    capacity = capacity
                )
            }

            // Mencari ayat yang melebihi kapasitas
            val heavy = remaining
                .filter { it.weight > capacity }
                .sortedByDescending { it.weight }

            if (heavy.isNotEmpty()) {

                warnings += PlanWarning(
                    type = PlanWarningType.SINGLE_AYAH_OVER_CAPACITY,
                    ayahIds = heavy.map { it.id },
                    observedWeight = heavy.first().weight,
                    capacity = capacity
                )
            }

            // SEGMENT_OVER_CAPACITY:
            // Menunggu persetujuan O-19.
        }

        // Beban per sesi dalam halaman Mushaf (tanpa masukan kapasitas)
        val maxPages = segments.maxOfOrNull { it.estimatedPages } ?: 0.0

        if (maxPages > VERY_HEAVY_PAGES + EPS) {

            warnings += PlanWarning(
                type = PlanWarningType.VERY_HEAVY_SESSION,
                heavySessionCount = segments.count {
                    it.estimatedPages > VERY_HEAVY_PAGES + EPS
                },
                maxPages = maxPages
            )

        } else if (maxPages > HEAVY_PAGES + EPS) {

            warnings += PlanWarning(
                type = PlanWarningType.HEAVY_SESSION,
                heavySessionCount = segments.count {
                    it.estimatedPages > HEAVY_PAGES + EPS
                },
                maxPages = maxPages
            )
        }

        return warnings
    }
}