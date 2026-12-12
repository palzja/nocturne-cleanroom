package id.nocturne.music.model

sealed interface DomainError {
    data object Network : DomainError

    data object Timeout : DomainError

    data object Unauthorized : DomainError

    data object Forbidden : DomainError

    data object NotFound : DomainError

    data object Conflict : DomainError

    data object StorageFull : DomainError

    data object PermissionDenied : DomainError

    data class Validation(val field: String) : DomainError

    data class Unexpected(val cause: Throwable? = null) : DomainError
}
