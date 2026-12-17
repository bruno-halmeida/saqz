package br.com.saqz.groups.adapter.input.http

import br.com.saqz.sharedkernel.media.ImageDecodeGate
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlin.math.roundToInt
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity

/** O repositório já conferiu vínculo e bloqueios antes de chegar aqui, inclusive em requisições condicionais. */
internal fun photoResponse(
    original: ByteArray,
    contentType: MediaType,
    version: String,
    ifNoneMatch: String?,
    preview: String?,
): ResponseEntity<ByteArray> {
    val size = Preview.entries.firstOrNull { it.key == preview }
    val etag = if (size == null) "\"$version\"" else "W/\"$version-${size.key}-1\""
    val matched = ifNoneMatch == etag
    val response = ResponseEntity.status(if (matched) HttpStatus.NOT_MODIFIED else HttpStatus.OK)
        .header(HttpHeaders.CACHE_CONTROL, "private, no-cache")
        .header(HttpHeaders.ETAG, etag)
    if (matched) return response.build()
    // A resposta padrão, usada pelos aplicativos e pelo editor, mantém os bytes e o tipo originais.
    if (size == null || original.size <= size.maxBytes) {
        return response.contentType(contentType).contentLength(original.size.toLong()).body(original)
    }
    val bytes = ImageDecodeGate.shared.withPermit { size.generate(original) }
    return response.contentType(MediaType.IMAGE_JPEG).contentLength(bytes.size.toLong()).body(bytes)
}

private enum class Preview(val key: String, val maxSide: Int, val maxBytes: Int) {
    COVER("cover", 768, 32_000),
    AVATAR("avatar", 96, 3_000),
    ;

    fun generate(original: ByteArray): ByteArray {
        val source = decode(original)
        val longest = maxOf(source.width, source.height)
        var side = minOf(maxSide, longest)
        // O tamanho de um JPEG varia com o conteúdo. A segunda tentativa parte sempre dos pixels de origem.
        while (true) {
            val scale = side.toDouble() / longest
            val image = BufferedImage(
                (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1),
                BufferedImage.TYPE_INT_RGB,
            )
            val graphics = image.createGraphics()
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                graphics.drawImage(source, 0, 0, image.width, image.height, Color.WHITE, null)
            } finally {
                graphics.dispose()
            }
            val output = ByteArrayOutputStream(maxBytes)
            MemoryCacheImageOutputStream(output).use { check(ImageIO.write(image, "jpeg", it)) }
            if (output.size() <= maxBytes) return output.toByteArray()
            check(side > 1)
            side = (side * 3 / 4).coerceAtLeast(1)
        }
    }

    private fun decode(original: ByteArray): BufferedImage =
        MemoryCacheImageInputStream(ByteArrayInputStream(original)).use { input ->
            val reader = ImageIO.getImageReaders(input).next()
            try {
                reader.input = input
                val longest = maxOf(reader.getWidth(0), reader.getHeight(0))
                val sample = (longest / maxSide).coerceAtLeast(1)
                val params = reader.defaultReadParam
                params.setSourceSubsampling(sample, sample, 0, 0)
                reader.read(0, params)
            } finally {
                reader.dispose()
            }
        }
}
