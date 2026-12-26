package lat.palm.hifzmate.domain.model

import java.time.Instant
import java.time.LocalDate

/** Murajaah hanya punya dua status; "dilewati" disamakan dengan "selesai". */
enum class RevisionStatus { PENDING, DONE }

/** Pilihan jeda murajaah. Pengguna boleh mencentang satu atau lebih. */
enum class RevisionInterval(val days: Long) {
    D1(1), D3(3), D7(7), D14(14), D30(30), D60(60), D90(90)
}

data class RevisionItem(
    val id: Long = 0,
    val userId: Long,
    val goalId: Long,
    val sourceSessionId: Long? = null,
    val startAyahId: Int,
    val endAyahId: Int,
    val scheduledDate: LocalDate,
    /** Urutan jeda yang dipilih (setelah diurutkan naik), mulai 1. */
    val stage: Int,
    val status: RevisionStatus,
    val completedAt: Instant? = null,
    val createdAt: Instant
)

enum class RevisionError {
    NO_ACTIVE_GOAL,
    INVALID_RANGE,
    AYAH_NOT_FOUND,
    NO_INTERVAL_SELECTED,
    ITEM_NOT_FOUND,
    ALREADY_DONE
}

sealed interface CreateRevisionResult {
    data class Created(val items: List<RevisionItem>) : CreateRevisionResult
    data class Rejected(val error: RevisionError) : CreateRevisionResult
}

sealed interface CompleteRevisionResult {
    data class Completed(val item: RevisionItem) : CompleteRevisionResult
    data class Rejected(val error: RevisionError) : CompleteRevisionResult
}
