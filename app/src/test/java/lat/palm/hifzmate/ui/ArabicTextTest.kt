package lat.palm.hifzmate.ui

import lat.palm.hifzmate.domain.model.QuranAyah
import lat.palm.hifzmate.ui.common.ArabicText
import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicTextTest {
    @Test
    fun angkaArabIndic() {
        assertEquals("\u0661", ArabicText.arabicIndic(1))
        assertEquals("\u0661\u0662\u0663", ArabicText.arabicIndic(123))
    }

    @Test
    fun formatMenempelkanNomorSetelahTandaAkhirAyat() {
        val a = QuranAyah(1, 1, 1, "AAA", 1, 1, 1)
        val b = QuranAyah(2, 1, 2, "BBB", 1, 1, 1)
        assertEquals("AAA \u06DD\u0661 BBB \u06DD\u0662", ArabicText.format(listOf(a, b)))
    }
}
