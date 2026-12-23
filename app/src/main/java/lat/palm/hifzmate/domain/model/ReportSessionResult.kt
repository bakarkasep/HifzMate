package lat.palm.hifzmate.domain.model

sealed interface ReportSessionResult {
    /**
     * Laporan sudah tersimpan atomik, termasuk jika tindak lanjut gagal.
     *
     * [newlyMasteredCount] adalah ayat yang baru menjadi MASTERED pada laporan/koreksi ini,
     * bukan jumlah keseluruhan ayat yang dikuasai dan bukan selisih bersih koreksi.
     * [goalCompleted] berarti seluruh ayat target sudah dikuasai saat laporan disimpan;
     * status target tetap ditangani oleh RecalculatePlanUseCase.
     * [replanFailed] menandai tindak lanjut (pembatalan alarm atau hitung ulang/jadwal
     * pengingat) yang gagal dan dapat dicoba ulang tanpa mengirim laporan lagi.
     */
    data class Reported(
        val recordId: Long,
        val sessionStatus: SessionStatus,
        val newlyMasteredCount: Int,
        val goalCompleted: Boolean,
        val replanFailed: Boolean = false
    ) : ReportSessionResult

    data class Rejected(val error: ReportError) : ReportSessionResult
}
