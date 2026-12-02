package dev.nilsschlegel.sso.api

import dev.nilsschlegel.sso.domain.Image
import io.ktor.http.CacheControl
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.cacheControl
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import kotlinx.serialization.Serializable
import java.util.Base64

private const val IMAGE_MAX_AGE_SECONDS = 31_536_000

@Serializable
data class ImageUpload(
    val data: String,
)

fun ImageUpload.bytes(): ByteArray =
    runCatching { Base64.getDecoder().decode(data.substringAfter("base64,")) }.getOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "data is not base64.")

fun versionedImageUrl(
    path: String,
    key: String?,
): String? = key?.let { "$path?v=${it.substringAfterLast('/')}" }

suspend fun ApplicationCall.respondImage(image: Image) {
    response.cacheControl(CacheControl.MaxAge(IMAGE_MAX_AGE_SECONDS, visibility = CacheControl.Visibility.Public))
    response.header("X-Content-Type-Options", "nosniff")
    response.header("Content-Security-Policy", "default-src 'none'")
    respondBytes(image.bytes, ContentType.parse(image.contentType))
}
