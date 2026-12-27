package lat.palm.hifzmate.data

import lat.palm.hifzmate.data.location.pickCityName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CityNamePickerTest {
    @Test fun `pakai kota bila ada`() = assertEquals("Bandung", pickCityName("Bandung", "Kota Bandung", "Jawa Barat"))
    @Test fun `lewati kosong dan spasi`() = assertEquals("Kab. Bogor", pickCityName("", " ", "Kab. Bogor"))
    @Test fun `semua kosong menghasilkan null`() = assertNull(pickCityName(null, "", " "))
    @Test fun `hasil dipangkas`() = assertEquals("Garut", pickCityName(" Garut ", null, null))
}
