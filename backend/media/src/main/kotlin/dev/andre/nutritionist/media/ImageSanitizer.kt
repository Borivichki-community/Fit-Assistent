package dev.andre.nutritionist.media

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageInputStream
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Фото после проверки: всегда JPEG без метаданных. */
class SanitizedImage(
    /** Выводится из содержимого, поэтому повторная загрузка того же фото ничего не меняет. */
    val id: UUID,
    val content: ByteArray,
    val width: Int,
    val height: Int,
)

/**
 * Принимает присланные пользователем фото. Файл перекодируется заново: так отсекаются не-картинки и
 * удаляются метаданные, включая координаты съёмки. Размеры проверяются до распаковки пикселей.
 */
object ImageSanitizer {
    const val CONTENT_TYPE = "image/jpeg"
    const val MAX_INPUT_BYTES = 2 * 1024 * 1024
    const val MAX_SIDE = 1600
    private const val MAX_SOURCE_SIDE = 6000
    private const val JPEG_QUALITY = 0.85f
    private val SUPPORTED_FORMATS = setOf("jpeg", "png")

    /** @throws IllegalArgumentException если это не поддерживаемое фото или оно слишком большое. */
    fun sanitize(content: ByteArray): SanitizedImage {
        require(content.isNotEmpty()) { "Image content must not be empty" }
        require(content.size <= MAX_INPUT_BYTES) { "Image must be at most ${MAX_INPUT_BYTES / 1024} KB" }
        val picture =
            try {
                fit(decode(content))
            } catch (broken: IOException) {
                throw IllegalArgumentException("Image content is corrupted", broken)
            }
        val encoded = encode(picture)
        return SanitizedImage(
            id = contentId(encoded),
            content = encoded,
            width = picture.width,
            height = picture.height,
        )
    }

    private fun decode(content: ByteArray): BufferedImage =
        MemoryCacheImageInputStream(ByteArrayInputStream(content)).use { input ->
            val readers = ImageIO.getImageReaders(input)
            require(readers.hasNext()) { "Only JPEG and PNG images are supported" }
            val reader = readers.next()
            try {
                require(reader.formatName.lowercase() in SUPPORTED_FORMATS) {
                    "Only JPEG and PNG images are supported"
                }
                reader.input = input
                require(reader.getWidth(0) in 1..MAX_SOURCE_SIDE && reader.getHeight(0) in 1..MAX_SOURCE_SIDE) {
                    "Image sides must be at most $MAX_SOURCE_SIDE pixels"
                }
                reader.read(0)
            } finally {
                reader.dispose()
            }
        }

    /** Уменьшает до [MAX_SIDE] и переносит на белый фон, потому что JPEG не хранит прозрачность. */
    private fun fit(source: BufferedImage): BufferedImage {
        val scale = minOf(1.0, MAX_SIDE.toDouble() / max(source.width, source.height))
        val width = max(1, (source.width * scale).roundToInt())
        val height = max(1, (source.height * scale).roundToInt())
        val target = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = target.createGraphics()
        try {
            graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR,
            )
            graphics.color = Color.WHITE
            graphics.fillRect(0, 0, width, height)
            graphics.drawImage(source, 0, 0, width, height, null)
        } finally {
            graphics.dispose()
        }
        return target
    }

    private fun encode(picture: BufferedImage): ByteArray {
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        val bytes = ByteArrayOutputStream()
        try {
            MemoryCacheImageOutputStream(bytes).use { output ->
                writer.output = output
                val parameters = writer.defaultWriteParam
                parameters.compressionMode = ImageWriteParam.MODE_EXPLICIT
                parameters.compressionQuality = JPEG_QUALITY
                writer.write(null, IIOImage(picture, null, null), parameters)
            }
        } finally {
            writer.dispose()
        }
        return bytes.toByteArray()
    }

    private fun contentId(content: ByteArray): UUID {
        val digest = java.nio.ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(content))
        return UUID(digest.long, digest.long)
    }
}
