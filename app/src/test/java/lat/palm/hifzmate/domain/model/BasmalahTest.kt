package lat.palm.hifzmate.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BasmalahTest {
    private val basmalah = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"

    @Test
    fun hanyaAyat1SelainFatihahDanTaubahYangBerawalan() {
        assertTrue(Basmalah.isPrefixed(2, 1))
        assertTrue(Basmalah.isPrefixed(114, 1))
        assertFalse(Basmalah.isPrefixed(1, 1))
        assertFalse(Basmalah.isPrefixed(9, 1))
        assertFalse(Basmalah.isPrefixed(2, 2))
    }

    @Test
    fun stripMembuangEmpatKataPertama() {
        assertEquals("الٓمٓ", Basmalah.strip("$basmalah الٓمٓ"))
    }

    @Test
    fun stripMenanganiEjaanBersyiddahDiAtTin() {
        val text = "بِّسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ وَٱلتِّينِ وَٱلزَّيْتُونِ"
        assertEquals("وَٱلتِّينِ وَٱلزَّيْتُونِ", Basmalah.strip(text))
    }

    @Test
    fun teksTanpaBasmalahTidakDiubah() {
        val text = "أَمْ يَقُولُونَ ٱفْتَرَىٰهُ ۖ قُلْ فَأْتُوا"
        assertEquals(text, Basmalah.strip(text))
        assertEquals("الٓمٓ", Basmalah.strip("الٓمٓ"))
    }
}
