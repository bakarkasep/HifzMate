package lat.palm.hifzmate.ui.target

import androidx.lifecycle.ViewModel

class TargetViewModel : ViewModel() {
    // Nanti di sini tempat memanggil UseCase dari PP-2 untuk memvalidasi target
    fun saveTarget(targetName: String, totalJuz: String) {
        // Logika dummy
        println("Menyimpan target: $targetName, $totalJuz Juz")
    }
}