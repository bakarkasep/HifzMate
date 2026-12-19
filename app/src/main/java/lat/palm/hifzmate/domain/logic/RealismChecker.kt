package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.Verse
import lat.palm.hifzmate.domain.model.Segment
import lat.palm.hifzmate.domain.model.PlanWarning
import lat.palm.hifzmate.domain.model.PlanWarningType
import kotlin.math.ceil

object RealismChecker {

    fun check(
        remaining: List<Verse>,
        availableSlotCount: Int,
        segments: List<Segment>,
        capacity: Int?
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
            }.toDouble() / sp

            // Beban rata-rata melebihi kapasitas
            if (t > capacity) {

                warnings += PlanWarning(
                    type = PlanWarningType.AVERAGE_OVER_CAPACITY,
                    observedWeight = ceil(t).toInt(),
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

        return warnings
    }
}