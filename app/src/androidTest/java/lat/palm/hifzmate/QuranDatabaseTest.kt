
package lat.palm.hifzmate

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lat.palm.hifzmate.data.database.HifzMateDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuranDatabaseTest {

    @Test
    fun testDatabaseCanReadQuranData() = runBlocking {

        val context =
            InstrumentationRegistry.getInstrumentation().targetContext

        val database = HifzMateDatabase.getDatabase(context)
        val dao = database.quranDao()

        // Tes jumlah surah
        val surahs = dao.getAllSurahs()
        assertEquals(114, surahs.size)

        // Tes total jumlah ayat berdasarkan metadata surah
        val totalAyahs = surahs.sumOf { it.ayah_count }
        assertEquals(6236, totalAyahs)

        // Tes pengambilan ayat Surah Al-Fatihah
        val fatihah = dao.getAyahsBySurah(1)

        assertEquals(7, fatihah.size)
        assertEquals(1, fatihah.first().ayah_number)
        assertFalse(fatihah.first().text_uthmani.isBlank())
    }
}
