package lat.palm.hifzmate.domain.logic

import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

class PlanningAuditTest {

    private fun fromWeights(
        startId: Int,
        weights: List<Int>
    ): List<Verse> =
        weights.mapIndexed { index, weight ->
            Verse(startId + index, weight.toDouble())
        }

    private val simulationC = fromWeights(
        6081, listOf(3, 5, 5, 4, 4, 3, 3, 4, 4, 4)
    )

    private val simulationD = fromWeights(
        288, listOf(15, 128, 32, 28, 27, 49)
    )

    @Test
    fun tc05SimulationBHeavyAyahIsNotSplit() {

        val material = fromWeights(1, listOf(4, 3, 60, 5, 4))

        val result = splitVerses(material, 2)

        assertEquals(
            listOf(Segment(1, 3, 67.0), Segment(4, 5, 9.0)),
            result
        )

        val warnings = RealismChecker.check(material, 2, result, 30.0)

        assertEquals(
            setOf(
                PlanWarningType.AVERAGE_OVER_CAPACITY,
                PlanWarningType.SINGLE_AYAH_OVER_CAPACITY
            ),
            warnings.map { it.type }.toSet()
        )
    }

    @Test
    fun tc06AndTc84RandomizedInvariants() {

        val random = Random(4242)

        repeat(500) {

            val n = random.nextInt(1, 101)
            val requested = random.nextInt(1, n + 1)

            // ID juga boleh memiliki celah karena ayat MASTERED dilewati.
            var id = 0

            val material = List(n) {
                id += random.nextInt(1, 4)
                Verse(id, random.nextInt(1, 151).toDouble())
            }

            val segments = splitVerses(material, requested)

            // I4: jumlah segmen tepat.
            assertEquals(requested, segments.size)

            val covered = mutableListOf<Verse>()

            for (segment in segments) {

                val part = material.filter {
                    it.id in segment.firstId..segment.lastId
                }

                // I1, I3: batas pada ayat nyata; segmen tidak kosong.
                assertTrue(part.isNotEmpty())
                assertEquals(part.first().id, segment.firstId)
                assertEquals(part.last().id, segment.lastId)

                // Bobot setiap segmen dihitung dari ayat utuh.
                assertEquals(part.sumOf { it.weight }, segment.weight, 1e-9)

                covered.addAll(part)
            }

            // I2, I5, I6: urutan sama, tanpa kehilangan atau duplikasi.
            assertEquals(material, covered)

            // I7: total bobot tetap.
            assertEquals(
                material.sumOf { it.weight },
                segments.sumOf { it.weight },
                1e-9
            )
        }
    }

    @Test
    fun tc86SimulationCTwoSessions() {

        assertEquals(
            listOf(
                Segment(6081, 6085, 21.0),
                Segment(6086, 6090, 18.0)
            ),
            splitVerses(simulationC, 2)
        )
    }

    @Test
    fun tc87SimulationCAndDThreeSessions() {

        assertEquals(
            listOf(
                Segment(6081, 6083, 13.0),
                Segment(6084, 6087, 14.0),
                Segment(6088, 6090, 12.0)
            ),
            splitVerses(simulationC, 3)
        )

        assertEquals(
            listOf(
                Segment(288, 289, 143.0),
                Segment(290, 290, 32.0),
                Segment(291, 293, 104.0)
            ),
            splitVerses(simulationD, 3)
        )
    }

    @Test
    fun tc88OnlySingleAyahWarningForSimulationD() {

        for (s in listOf(3, 6)) {

            val segments = splitVerses(simulationD, s)
            val warnings = RealismChecker.check(
                simulationD, s, segments, 100.0
            )

            assertEquals(
                listOf(PlanWarningType.SINGLE_AYAH_OVER_CAPACITY),
                warnings.map { it.type }
            )

            assertEquals(listOf(289), warnings.single().ayahIds)
            assertEquals(128.0, requireNotNull(warnings.single().observedWeight), 1e-9)

            val containingHeavyAyah = segments.filter {
                289 in it.firstId..it.lastId
            }

            assertEquals(1, containingHeavyAyah.size)
            assertTrue(containingHeavyAyah.single().weight >= 128)
        }
    }

    @Test
    fun tc89ThreeAyahsFiveSlots() {

        val now = Instant.parse("2026-01-05T00:00:00Z")
        val date = LocalDate.of(2026, 1, 5)

        val slots = (1..5).map { index ->
            val start = now.plusSeconds(index * 3600L)
            SessionSlot(
                date = date,
                scheduleId = index.toLong(),
                scheduleLabel = "Sesi $index",
                scheduledAt = start,
                windowEndAt = start.plusSeconds(1800),
                existing = null
            )
        }

        val plan = planSessions(
            remaining = fromWeights(1, listOf(3, 5, 7)),
            slots = slots,
            activeScheduleCount = 5,
            t = now,
            capacity = null
        ) as Plan.Scheduled

        assertEquals(3, plan.assignments.size)
        assertTrue(plan.assignments.all { it.second.firstId == it.second.lastId })

        assertEquals(
            listOf(PlanWarningType.TOO_MANY_SLOTS),
            plan.warnings.map { it.type }
        )
    }

    @Test
    fun tc83WordCountMappingFixture() {

        // Nilai contoh dari panduan, bukan hasil query database nyata.
        val examples = listOf(
            QuranAyah(289, 2, 282, "", 128, 3, 48),
            QuranAyah(6081, 93, 2, "", 3, 30, 596)
        )

        assertEquals(
            listOf(Verse(289, 128.0, 48), Verse(6081, 3.0, 596)),
            examples.map { it.toVerse() }
        )

        assertTrue(examples.all { it.toVerse().weight > 0 })
    }

    @Test
    fun tc95SameRangeFromJuzAndPageFixture() = runBlocking {

        // Fixture saja. Padanan rentang data nyata masih perlu diuji.
        val reader = FakeQuranReader()
        val converter = RangeConverter(reader)

        val fromJuz = converter.fromJuz(1, 1) as RangeResult.Valid
        val fromPage = converter.fromPage(1, 2) as RangeResult.Valid

        assertEquals(fromJuz, fromPage)

        val juzVerses = reader.getAyahsInRange(
            fromJuz.startId, fromJuz.endId
        ).map { it.toVerse() }

        val pageVerses = reader.getAyahsInRange(
            fromPage.startId, fromPage.endId
        ).map { it.toVerse() }

        assertEquals(splitVerses(juzVerses, 3), splitVerses(pageVerses, 3))
    }
}
