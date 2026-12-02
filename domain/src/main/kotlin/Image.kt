package dev.nilsschlegel.sso.domain

class Image(
    val bytes: ByteArray,
    val contentType: String,
) {
    companion object {
        const val MAX_BYTES = 1024 * 1024

        fun typeOf(bytes: ByteArray): String? =
            when {
                bytes.startsWith(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> "image/png"
                bytes.startsWith(0xFF, 0xD8, 0xFF) -> "image/jpeg"
                bytes.size >= 12 &&
                    bytes.startsWith(0x52, 0x49, 0x46, 0x46) &&
                    bytes.copyOfRange(8, 12).contentEquals("WEBP".toByteArray()) -> "image/webp"
                else -> null
            }

        fun of(bytes: ByteArray): Image {
            if (bytes.size > MAX_BYTES) throw DomainException.Invalid("An image can be at most 1 MB.")
            val type = typeOf(bytes) ?: throw DomainException.Invalid("An image must be a PNG, JPEG or WebP file.")
            return Image(bytes, type)
        }

        private fun ByteArray.startsWith(vararg prefix: Int): Boolean =
            size >= prefix.size && prefix.indices.all { this[it] == prefix[it].toByte() }
    }
}

interface ImageStore {
    fun put(
        key: String,
        image: Image,
    )

    fun get(key: String): Image?

    fun delete(key: String)
}
