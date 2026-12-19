package lat.palm.hifzmate.domain.repository

interface TransactionRunner {

    suspend fun <T> run(
        block: suspend () -> T
    ): T
}