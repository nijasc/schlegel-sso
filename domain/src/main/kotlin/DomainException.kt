package dev.nilsschlegel.sso.domain

sealed class DomainException(
    override val message: String,
) : RuntimeException(message) {
    class Invalid(
        message: String,
    ) : DomainException(message)

    class NotFound(
        message: String,
    ) : DomainException(message)

    class Conflict(
        message: String,
    ) : DomainException(message)

    class Forbidden(
        message: String,
    ) : DomainException(message)
}
