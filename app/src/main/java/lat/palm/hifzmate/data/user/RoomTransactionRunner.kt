package lat.palm.hifzmate.data.user

import androidx.room.withTransaction
import lat.palm.hifzmate.domain.repository.TransactionRunner

class RoomTransactionRunner(
    private val db: HifzMateUserDatabase
) : TransactionRunner {

    override suspend fun <T> run(
        block: suspend () -> T
    ): T {
        return db.withTransaction {
            block()
        }
    }
}
