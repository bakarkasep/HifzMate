package lat.palm.hifzmate.domain.model

sealed interface SessionReport {
    /** Seluruh materi sesi dikuasai. */
    object Completed : SessionReport

    /** Satu rentang berurutan, bebas di dalam rentang sesi. */
    data class Partial(val startAyahId: Int, val endAyahId: Int) : SessionReport

    /** Tidak ada ayat yang dikuasai. */
    object Failed : SessionReport
}
