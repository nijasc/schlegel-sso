package dev.nilsschlegel.sso.domain

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ImageTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 16)
    private val webp = "RIFF".toByteArray() + byteArrayOf(36, 0, 0, 0) + "WEBPVP8 ".toByteArray()

    @Test
    fun `png jpeg and webp are recognised by their magic bytes`() {
        assertEquals("image/png", Image.typeOf(png))
        assertEquals("image/jpeg", Image.typeOf(jpeg))
        assertEquals("image/webp", Image.typeOf(webp))
    }

    @Test
    fun `the shortest valid headers are enough`() {
        assertEquals("image/png", Image.typeOf(png.copyOf(8)))
        assertEquals("image/jpeg", Image.typeOf(jpeg.copyOf(3)))
        assertEquals("image/webp", Image.typeOf(webp.copyOf(12)))
    }

    @Test
    fun `other content is not recognised as an image`() {
        listOf(
            ByteArray(0),
            byteArrayOf(0x89.toByte(), 0x50, 0x4E),
            png.copyOf(7),
            "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".toByteArray(),
            "<?xml version=\"1.0\"?><svg/>".toByteArray(),
            "hello world".toByteArray(),
            "GIF89a......".toByteArray(),
            "RIFF$\u0000\u0000\u0000WAVEfmt ".toByteArray(),
            "RIFFWEBP".toByteArray(),
            webp.copyOf(11),
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()),
            byteArrayOf(0) + png,
        ).forEach { assertNull(Image.typeOf(it), it.decodeToString()) }
    }

    @Test
    fun `an image keeps its bytes and detected content type`() {
        val image = Image.of(jpeg)
        assertContentEquals(jpeg, image.bytes)
        assertEquals("image/jpeg", image.contentType)
        assertEquals("image/png", Image.of(png).contentType)
        assertEquals("image/webp", Image.of(webp).contentType)
    }

    @Test
    fun `unknown formats are invalid`() {
        assertFailsWith<DomainException.Invalid> { Image.of(ByteArray(0)) }
        assertFailsWith<DomainException.Invalid> { Image.of("<svg></svg>".toByteArray()) }
        assertFailsWith<DomainException.Invalid> { Image.of("GIF89a......".toByteArray()) }
    }

    @Test
    fun `an image may be at most one megabyte`() {
        assertEquals(1024 * 1024, Image.MAX_BYTES)
        val exact = png + ByteArray(Image.MAX_BYTES - png.size)
        assertEquals(Image.MAX_BYTES, Image.of(exact).bytes.size)
        assertFailsWith<DomainException.Invalid> { Image.of(exact + byteArrayOf(0)) }
    }

    @Test
    fun `the size is checked before the format`() {
        val error = assertFailsWith<DomainException.Invalid> { Image.of(ByteArray(Image.MAX_BYTES + 1)) }
        assertEquals("An image can be at most 1 MB.", error.message)
    }
}
