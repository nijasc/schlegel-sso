package dev.nilsschlegel.sso.infrastructure.profile

import java.net.URI
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class S3SignerTest {
    private val emptyHash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    private val signer = S3Signer("us-east-1", "AKIAIOSFODNN7EXAMPLE", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY")
    private val time = ZonedDateTime.of(2013, 5, 24, 0, 0, 0, 0, ZoneOffset.UTC)
    private val host = "examplebucket.s3.amazonaws.com"

    private fun getObjectHeaders() =
        mapOf(
            "Host" to host,
            "Range" to "bytes=0-9",
            "x-amz-content-sha256" to emptyHash,
            "x-amz-date" to "20130524T000000Z",
        )

    @Test
    fun `the get object example of the aws documentation is reproduced`() {
        val authorization = signer.authorization("GET", URI("https://$host/test.txt"), getObjectHeaders(), emptyHash, time)
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request, " +
                "SignedHeaders=host;range;x-amz-content-sha256;x-amz-date, " +
                "Signature=f0e8bdb87c964420e857bd35b5d6ed310bd44f0170aba48dd91039c6036bdb41",
            authorization,
        )
    }

    @Test
    fun `header names are case insensitive and their order does not matter`() {
        val expected = signer.authorization("GET", URI("https://$host/test.txt"), getObjectHeaders(), emptyHash, time)
        val shuffled =
            linkedMapOf(
                "X-AMZ-DATE" to "20130524T000000Z",
                "range" to "  bytes=0-9  ",
                "X-Amz-Content-Sha256" to emptyHash,
                "HOST" to host,
            )
        assertEquals(expected, signer.authorization("GET", URI("https://$host/test.txt"), shuffled, emptyHash, time))
    }

    @Test
    fun `the list objects example of the aws documentation is reproduced`() {
        val headers = mapOf("host" to host, "x-amz-content-sha256" to emptyHash, "x-amz-date" to "20130524T000000Z")
        val authorization = signer.authorization("GET", URI("https://$host/?max-keys=2&prefix=J"), headers, emptyHash, time)
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request, " +
                "SignedHeaders=host;x-amz-content-sha256;x-amz-date, " +
                "Signature=34b48302e7b5fa45bde8084f4b7868a86f0a534bc59db6670ed5711ef69dc6f7",
            authorization,
        )
    }

    @Test
    fun `the get bucket lifecycle example of the aws documentation is reproduced`() {
        val headers = mapOf("host" to host, "x-amz-content-sha256" to emptyHash, "x-amz-date" to "20130524T000000Z")
        val authorization = signer.authorization("GET", URI("https://$host/?lifecycle"), headers, emptyHash, time)
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request, " +
                "SignedHeaders=host;x-amz-content-sha256;x-amz-date, " +
                "Signature=fea454ca298b7da1c68078a5d1bdbfbbe0d65c699e0f91ac7a200a0136783543",
            authorization,
        )
    }

    @Test
    fun `query parameters are signed in sorted order`() {
        val headers = mapOf("host" to host, "x-amz-content-sha256" to emptyHash, "x-amz-date" to "20130524T000000Z")
        assertEquals(
            signer.authorization("GET", URI("https://$host/?max-keys=2&prefix=J"), headers, emptyHash, time),
            signer.authorization("GET", URI("https://$host/?prefix=J&max-keys=2"), headers, emptyHash, time),
        )
    }

    @Test
    fun `an empty path is signed as the root`() {
        val headers = mapOf("host" to host, "x-amz-content-sha256" to emptyHash, "x-amz-date" to "20130524T000000Z")
        assertEquals(
            signer.authorization("GET", URI("https://$host/"), headers, emptyHash, time),
            signer.authorization("GET", URI("https://$host"), headers, emptyHash, time),
        )
    }

    @Test
    fun `method path payload region and key all change the signature`() {
        val uri = URI("https://$host/test.txt")
        val base = signer.authorization("GET", uri, getObjectHeaders(), emptyHash, time)
        assertNotEquals(base, signer.authorization("PUT", uri, getObjectHeaders(), emptyHash, time))
        assertNotEquals(base, signer.authorization("GET", URI("https://$host/test2.txt"), getObjectHeaders(), emptyHash, time))
        assertNotEquals(base, signer.authorization("GET", uri, getObjectHeaders(), "0".repeat(64), time))
        assertNotEquals(
            base,
            S3Signer(
                "eu-central-1",
                "AKIAIOSFODNN7EXAMPLE",
                "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
            ).authorization("GET", uri, getObjectHeaders(), emptyHash, time),
        )
        assertNotEquals(
            base,
            S3Signer("us-east-1", "AKIAIOSFODNN7EXAMPLE", "other").authorization("GET", uri, getObjectHeaders(), emptyHash, time),
        )
        assertNotEquals(base, signer.authorization("GET", uri, getObjectHeaders(), emptyHash, time.plusDays(1)))
    }

    @Test
    fun `the payload hash helper is lower case hex sha256`() {
        assertEquals(emptyHash, S3Signer.sha256Hex(ByteArray(0)))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", S3Signer.sha256Hex("abc".toByteArray()))
    }

    @Test
    fun `the amz date format is compact utc`() {
        assertEquals("20130524T000000Z", time.format(S3Signer.AMZ_DATE))
        assertEquals("20261202T134501Z", ZonedDateTime.of(2026, 12, 2, 13, 45, 1, 0, ZoneOffset.UTC).format(S3Signer.AMZ_DATE))
    }
}
