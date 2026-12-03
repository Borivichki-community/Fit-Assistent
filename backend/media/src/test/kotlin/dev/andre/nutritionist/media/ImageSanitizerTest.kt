package dev.andre.nutritionist.media

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class ImageSanitizerTest {
    @Test
    fun `large png becomes a bounded jpeg with a content based id`() {
        val source = picture(3200, 800, "png")

        val first = ImageSanitizer.sanitize(source)
        val second = ImageSanitizer.sanitize(source)

        assertEquals(ImageSanitizer.MAX_SIDE, first.width)
        assertEquals(400, first.height)
        assertEquals(first.id, second.id)
        assertArrayEquals(first.content, second.content)
        val decoded = ImageIO.read(ByteArrayInputStream(first.content))
        assertEquals(ImageSanitizer.MAX_SIDE, decoded.width)
        // Сигнатура JPEG.
        assertEquals(0xFF.toByte(), first.content[0])
        assertEquals(0xD8.toByte(), first.content[1])
    }

    @Test
    fun `non images unsupported formats and oversized input are rejected`() {
        assertThrows<IllegalArgumentException> { ImageSanitizer.sanitize(ByteArray(0)) }
        assertThrows<IllegalArgumentException> { ImageSanitizer.sanitize("not an image".toByteArray()) }
        assertThrows<IllegalArgumentException> { ImageSanitizer.sanitize(picture(10, 10, "gif")) }
        assertThrows<IllegalArgumentException> {
            ImageSanitizer.sanitize(ByteArray(ImageSanitizer.MAX_INPUT_BYTES + 1))
        }
        assertThrows<IllegalArgumentException> { ImageSanitizer.sanitize(picture(6001, 1, "png")) }
    }

    private fun picture(
        width: Int,
        height: Int,
        format: String,
    ): ByteArray {
        val bytes = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, bytes)
        return bytes.toByteArray()
    }
}
