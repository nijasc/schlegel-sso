package dev.nilsschlegel.sso.domain.profile

class Avatar(
    val bytes: ByteArray,
    val contentType: String,
)

interface AvatarStore {
    fun put(
        key: String,
        avatar: Avatar,
    )

    fun get(key: String): Avatar?

    fun delete(key: String)
}
