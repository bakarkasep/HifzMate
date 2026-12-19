package lat.palm.hifzmate.domain.model

sealed interface Outcome<out E> {

    object Success : Outcome<Nothing>

    data class Failure<E>(
        val code: E
    ) : Outcome<E>
}