
package lat.palm.hifzmate

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lat.palm.hifzmate.data.database.HifzMateDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuranDatabaseTest {

    private suspend fun getDao() =
        HifzMateDatabase.getDatabase(
            InstrumentationRegistry.getInstrumentation().targetContext
        ).quranDao()

    @Test
    fun testDatabaseCanReadQuranData() = runBlocking {
        val dao = getDao()

        val surahs = dao.getAllSurahs()

        assertEquals(114, surahs.size)
        assertEquals(6236, surahs.sumOf { it.ayah_count })

        val fatihah = dao.getAyahsBySurah(1)

        assertEquals(7, fatihah.size)
        assertEquals(1, fatihah.first().ayah_number)
        assertFalse(fatihah.first().text_uthmani.isBlank())
    }

    @Test
    fun testAll6236AyahsCanBeRead() = runBlocking {
        val dao = getDao()

        val allAyahs = dao.getAyahsInRange(1, 6236)

        assertEquals(6236, allAyahs.size)
        assertEquals(6236, allAyahs.map { it.id }.distinct().size)

        assertEquals(1, allAyahs.first().id)
        assertEquals(6236, allAyahs.last().id)

        assertTrue(
            allAyahs.all { it.text_uthmani.isNotBlank() }
        )
    }

    @Test
    fun testEverySurahHasCorrectAyahCount() = runBlocking {
        val dao = getDao()
        val surahs = dao.getAllSurahs()

        for (surah in surahs) {
            val ayahs = dao.getAyahsBySurah(surah.id)

            assertEquals(
                "Jumlah ayat salah pada surah ${surah.id}",
                surah.ayah_count,
                ayahs.size
            )

            assertEquals(1, ayahs.first().ayah_number)
            assertEquals(surah.ayah_count, ayahs.last().ayah_number)

            assertTrue(
                "Nomor ayat tidak berurutan pada surah ${surah.id}",
                ayahs.map { it.ayah_number } ==
                        (1..surah.ayah_count).toList()
            )

            assertTrue(
                "Ada teks kosong pada surah ${surah.id}",
                ayahs.all { it.text_uthmani.isNotBlank() }
            )
        }
    }

    @Test
    fun testFirstAndLastAyahOfQuran() = runBlocking {
        val dao = getDao()

        val firstAyah = dao.getAyah(1, 1)
        val lastAyah = dao.getAyah(114, 6)

        assertNotNull(firstAyah)
        assertNotNull(lastAyah)

        assertFalse(firstAyah!!.text_uthmani.isBlank())
        assertFalse(lastAyah!!.text_uthmani.isBlank())

        assertEquals(1, firstAyah.id)
        assertEquals(6236, lastAyah.id)
    }

    @Test
    fun testJuzAndPageMetadataAreValid() = runBlocking {
        val dao = getDao()
        val allAyahs = dao.getAyahsInRange(1, 6236)

        assertTrue(allAyahs.all { it.juz in 1..30 })
        assertTrue(allAyahs.all { it.page in 1..604 })

        for (juz in 1..30) {
            val ayahs = dao.getAyahsByJuz(juz)

            assertTrue(
                "Juz $juz tidak memiliki ayat",
                ayahs.isNotEmpty()
            )

            assertEquals(
                ayahs.first().id,
                dao.getFirstAyahIdOfJuz(juz)
            )

            assertEquals(
                ayahs.last().id,
                dao.getLastAyahIdOfJuz(juz)
            )
        }
    }

    @Test
    fun testEveryPageHasAyahData() = runBlocking {
        val dao = getDao()

        for (page in 1..604) {
            val ayahs = dao.getAyahsByPage(page)

            assertTrue(
                "Halaman $page tidak memiliki ayat",
                ayahs.isNotEmpty()
            )

            assertEquals(
                ayahs.first().id,
                dao.getFirstAyahIdFromPage(page)
            )
        }
    }
}
