package dev.nilsschlegel.sso.infrastructure.profile

import dev.nilsschlegel.sso.domain.profile.Avatar
import dev.nilsschlegel.sso.domain.profile.AvatarStore
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class S3Settings(
    val endpoint: String,
    val bucket: String,
    val region: String,
    val accessKeyId: String,
    val secretAccessKey: String,
)

class S3Signer(
    private val region: String,
    private val accessKeyId: String,
    private val secretAccessKey: String,
) {
    fun authorization(
        method: String,
        uri: URI,
        headers: Map<String, String>,
        payloadHash: String,
        time: ZonedDateTime,
    ): String {
        val amzDate = time.format(AMZ_DATE)
        val date = amzDate.take(8)
        val signed = headers.mapKeys { it.key.lowercase() }.mapValues { it.value.trim() }.toSortedMap()
        val canonicalRequest =
            listOf(
                method,
                uri.rawPath.ifEmpty { "/" },
                canonicalQuery(uri.rawQuery),
                signed.entries.joinToString("") { "${it.key}:${it.value}\n" },
                signed.keys.joinToString(";"),
                payloadHash,
            ).joinToString("\n")
        val scope = "$date/$region/s3/aws4_request"
        val stringToSign = listOf(ALGORITHM, amzDate, scope, sha256Hex(canonicalRequest.toByteArray())).joinToString("\n")
        val key =
            listOf(date, region, "s3", "aws4_request").fold("AWS4$secretAccessKey".toByteArray()) { acc, part ->
                hmac(acc, part)
            }
        val signature = hmac(key, stringToSign).toHexString()
        return "$ALGORITHM Credential=$accessKeyId/$scope, SignedHeaders=${signed.keys.joinToString(";")}, Signature=$signature"
    }

    private fun canonicalQuery(raw: String?): String =
        raw
            ?.split('&')
            ?.filter { it.isNotEmpty() }
            ?.map { it.substringBefore('=') to it.substringAfter('=', "") }
            ?.sortedWith(compareBy({ it.first }, { it.second }))
            ?.joinToString("&") { "${it.first}=${it.second}" }
            .orEmpty()

    companion object {
        private const val ALGORITHM = "AWS4-HMAC-SHA256"
        val AMZ_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

        fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

        private fun hmac(
            key: ByteArray,
            data: String,
        ): ByteArray = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data.toByteArray())
    }
}

class S3AvatarStore(
    private val settings: S3Settings,
    private val client: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
) : AvatarStore {
    private val signer = S3Signer(settings.region, settings.accessKeyId, settings.secretAccessKey)

    fun ensureBucket() {
        val head = send("HEAD", bucketUri(), ByteArray(0), null)
        if (head.statusCode() ==
            404
        ) {
            check(
                send("PUT", bucketUri(), ByteArray(0), null).statusCode() in 200..299,
            ) { "Could not create bucket ${settings.bucket}" }
        }
    }

    override fun put(
        key: String,
        avatar: Avatar,
    ) {
        val response = send("PUT", objectUri(key), avatar.bytes, avatar.contentType)
        check(response.statusCode() in 200..299) { "Storing $key failed with ${response.statusCode()}" }
    }

    override fun get(key: String): Avatar? {
        val response = send("GET", objectUri(key), ByteArray(0), null)
        if (response.statusCode() == 404) return null
        check(response.statusCode() in 200..299) { "Reading $key failed with ${response.statusCode()}" }
        return Avatar(response.body(), response.headers().firstValue("content-type").orElse("application/octet-stream"))
    }

    override fun delete(key: String) {
        val response = send("DELETE", objectUri(key), ByteArray(0), null)
        check(response.statusCode() in 200..299 || response.statusCode() == 404) { "Deleting $key failed with ${response.statusCode()}" }
    }

    private fun bucketUri(): URI = URI("${settings.endpoint.trimEnd('/')}/${encode(settings.bucket)}")

    private fun objectUri(key: String): URI = URI("${bucketUri()}/${key.split('/').joinToString("/", transform = ::encode)}")

    private fun send(
        method: String,
        uri: URI,
        body: ByteArray,
        contentType: String?,
    ): HttpResponse<ByteArray> {
        val time = ZonedDateTime.now(ZoneOffset.UTC)
        val payloadHash = S3Signer.sha256Hex(body)
        val host = if (uri.port == -1) uri.host else "${uri.host}:${uri.port}"
        val headers =
            buildMap {
                put("host", host)
                put("x-amz-content-sha256", payloadHash)
                put("x-amz-date", time.format(S3Signer.AMZ_DATE))
                if (contentType != null) put("content-type", contentType)
            }
        val request =
            HttpRequest
                .newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .method(method, if (body.isEmpty()) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofByteArray(body))
                .apply { headers.filterKeys { it != "host" }.forEach { (name, value) -> header(name, value) } }
                .header("authorization", signer.authorization(method, uri, headers, payloadHash, time))
                .build()
        return client.send(request, HttpResponse.BodyHandlers.ofByteArray())
    }

    private fun encode(segment: String): String = URLEncoder.encode(segment, Charsets.UTF_8).replace("+", "%20").replace("%7E", "~")
}
