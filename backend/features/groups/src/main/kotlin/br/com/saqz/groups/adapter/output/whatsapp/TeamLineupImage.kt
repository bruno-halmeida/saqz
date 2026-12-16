package br.com.saqz.groups.adapter.output.whatsapp

import br.com.saqz.groups.application.communication.WhatsAppTeamLineup
import br.com.saqz.groups.application.communication.WhatsAppTeamLineup.Player
import br.com.saqz.groups.application.teams.LineupRenderer
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.font.LineBreakMeasurer
import java.awt.font.TextAttribute
import java.awt.font.TextLayout
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.text.AttributedString
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageOutputStream

/** Arte pública do sorteio. A entrada contém apenas os dados do jogo e as figurinhas por time. */
object TeamLineupImage : LineupRenderer {
    override fun jpeg(lineup: WhatsAppTeamLineup) = render(lineup.groupName, lineup.schedule, lineup.venue, lineup.teams)

    private val blue = Color(0x0638df)
    private val lime = Color(0xc7f300)
    private val navy = Color(0x0a1537)
    private val muted = Color(0x52607c)
    private val badges = listOf(blue, lime, navy)
    private val context = FontRenderContext(null, true, true)
    private val whitespace = Regex("\\s+")
    private fun asset(name: String) = checkNotNull(javaClass.getResourceAsStream("/lineup/$name"))
    private val display by lazy { asset("anybody_expanded_extrabold.ttf").use { Font.createFont(Font.TRUETYPE_FONT, it) } }
    private val inter by lazy { asset("inter_semibold.ttf").use { Font.createFont(Font.TRUETYPE_FONT, it) } }
    private val logo by lazy { asset("saqz-logo-negativo.png").use { ImageIO.read(it) } }
    private val ball by lazy { asset("saqz-volleyball.png").use { ImageIO.read(it) } }

    fun render(groupName: String, schedule: String, venue: String, teams: Map<Int, List<Player>>): ByteArray {
        val title = lines(groupName, display, 77, 968).let {
            if (it.size == 1) it else lines(groupName, display, 52, 968)
        }
        val location = lines(venue, inter, 36, 480).let {
            if (it.size == 1) it else lines(venue, inter, 36, 915)
        }
        val stacked = location.size > 1 || location.first().visibleAdvance > 480
        val headerHeight = 326 + 60 * (title.size - 1) + (if (stacked) 52 else 0) + 44 * (location.size - 1)
        // Reduz a fonte só em listas extensas para limitar o tamanho da imagem e a memória ocupada.
        val cards = sequenceOf(36, 32, 24, 18, 14, 10).map { size ->
            teams.toSortedMap().map { (number, players) -> Card(number, players, size) }
        }.first { cards -> cards.sumOf { it.height } <= 8500 }
        val height = headerHeight + 94 + cards.sumOf { it.height + 22 }
        val image = BufferedImage(1080, maxOf(1350, height), BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            g.color = Color(0xedf2fb)
            g.fillRect(0, 0, image.width, image.height)
            g.header(headerHeight, title, schedule, location, stacked)
            var y = headerHeight + 20
            for (card in cards) {
                g.card(card, y)
                y += card.height + 22
            }
            g.color = muted
            g.font = inter.deriveFont(32f)
            val signature = "Organizado com Saqz"
            g.drawString(signature, (image.width - g.fontMetrics.stringWidth(signature)) / 2, image.height - 34)
        } finally {
            g.dispose()
        }
        return jpeg(image)
    }

    private fun lines(text: String, font: Font, size: Int, width: Int): List<TextLayout> {
        val clean = text.trim().replace(whitespace, " ").ifBlank { "—" }
        val attributed = AttributedString(clean)
        attributed.addAttribute(TextAttribute.FONT, font.deriveFont(size.toFloat()))
        val measurer = LineBreakMeasurer(attributed.iterator, context)
        return buildList {
            while (measurer.position < clean.length) add(measurer.nextLayout(width.toFloat()))
        }
    }

    // Duas colunas, lidas de cima para baixo. Uma quebra de linha expande a linha nas duas colunas.
    private class Card(val number: Int, val roster: List<Player>, val size: Int) {
        val players = roster.map { lines(it.name, inter, size, 425 - size * 9 / 4) }
        val middle = (players.size + 1) / 2
        val lineHeight = size + 4
        val rows = List(middle) { i ->
            maxOf(size * 17 / 6, 10 + lineHeight * maxOf(players[i].size, players.getOrNull(i + middle)?.size ?: 0))
        }
        val height = 120 + rows.sum()
    }

    private fun Graphics2D.header(
        height: Int,
        title: List<TextLayout>,
        schedule: String,
        location: List<TextLayout>,
        stacked: Boolean,
    ) {
        color = blue
        fillRect(0, 0, 1080, height)
        clipRect(0, 0, 1080, height)
        composite = AlphaComposite.SrcOver.derive(0.14f)
        drawImage(ball, 640, -165, null)
        composite = AlphaComposite.SrcOver
        clip = null
        drawImage(logo, 54, 42, null)
        color = Color.WHITE
        title.forEachIndexed { i, line -> line.draw(this, 52f, 205f + 60 * i) }

        val y = 280 + 60 * (title.size - 1)
        color = lime
        stroke = BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        drawRoundRect(57, y - 27, 32, 30, 10, 10)
        drawLine(57, y - 17, 89, y - 17)
        for (x in listOf(65, 81)) drawLine(x, y - 32, x, y - 23)
        color = Color.WHITE
        font = inter.deriveFont(36f)
        drawString(schedule, 106, y)
        val x = if (stacked) 73 else 515
        val baseline = if (stacked) y + 52 else y
        translate(x, baseline - 14)
        color = lime
        draw(Path2D.Float().apply {
            moveTo(0.0, 19.0)
            curveTo(-8.0, 10.0, -15.0, 3.0, -15.0, -5.0)
            curveTo(-15.0, -25.0, 15.0, -25.0, 15.0, -5.0)
            curveTo(15.0, 3.0, 8.0, 10.0, 0.0, 19.0)
        })
        drawOval(-5, -10, 10, 10)
        translate(-x, 14 - baseline)
        color = Color.WHITE
        location.forEachIndexed { i, line -> line.draw(this, x + 33f, baseline + 44f * i) }
    }

    private fun Graphics2D.card(card: Card, y: Int) {
        val badge = badges[(card.number - 1) % badges.size]
        color = Color.WHITE
        fillRoundRect(36, y, 1008, card.height, 60, 60)
        color = navy
        font = display.deriveFont(44f)
        drawString("Time", 74, y + 69)
        val original = transform
        translate(274, y + 52)
        shear(-0.16, 0.0)
        color = badge
        fillRoundRect(-49, -29, 98, 58, 24, 24)
        transform = original
        font = display.deriveFont(39f)
        color = if (badge == lime) navy else Color.WHITE
        val number = card.number.toString().padStart(2, '0')
        drawString(number, 274 - fontMetrics.stringWidth(number) / 2, y + 68)
        color = muted
        font = inter.deriveFont(33f)
        val count = if (card.players.size == 1) "1 jogador" else "${card.players.size} jogadores"
        drawString(count, 1004 - fontMetrics.stringWidth(count), y + 65)

        color = Color(0xd8e0ee)
        if (card.players.size > 1) fillRect(539, y + 105, 2, card.height - 140)
        color = navy
        var top = y + 94
        for ((i, height) in card.rows.withIndex()) {
            for (side in 0..1) {
                val index = i + side * card.middle
                val lines = card.players.getOrNull(index) ?: continue
                val x = if (side == 0) 74 else 578
                val center = top + height / 2
                playerBadge(card.roster[index], x, center, card.size)
                val first = center - (lines.size - 1) * card.lineHeight / 2f + card.size * 0.36f
                lines.forEachIndexed { j, line -> line.draw(this, x + 2.25f * card.size, first + j * card.lineHeight) }
            }
            top += height
        }
    }

    private fun Graphics2D.playerBadge(player: Player, x: Int, center: Int, size: Int) {
        val g = create() as Graphics2D
        try {
            g.translate(x + size * 0.8, center.toDouble())
            g.rotate(0.075)
            g.scale(size / 30.0, size / 30.0)
            g.color = navy
            g.fillRoundRect(-29, -36, 58, 72, 14, 14)
            val portrait = g.create() as Graphics2D
            try {
                portrait.clip(java.awt.geom.RoundRectangle2D.Double(-27.0, -34.0, 54.0, 66.0, 11.0, 11.0))
                portrait.clipRect(-27, -34, 54, 53)
                portrait.color = Color(0xd3e8ff)
                portrait.fillRect(-27, -34, 54, 53)
                val photo = player.photo?.let { bytes ->
                    try { bytes.inputStream().use { ImageIO.read(it) } } catch (_: java.io.IOException) { null }
                }
                if (photo != null) {
                    val side = minOf(photo.width, photo.height)
                    val left = (photo.width - side) / 2
                    val top = (photo.height - side) / 2
                    portrait.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                    portrait.drawImage(photo, -27, -34, 27, 20, left, top, left + side, top + side, null)
                } else {
                    val parts = player.name.trim().split(whitespace)
                    val initials = parts.take(2).joinToString("") { it.take(1) }.uppercase()
                    portrait.color = blue
                    portrait.font = inter.deriveFont(26f)
                    portrait.drawString(initials, -portrait.fontMetrics.stringWidth(initials) / 2, 2)
                }
            } finally {
                portrait.dispose()
            }
            // Mesmo grafismo para todos. Nenhuma barra depende da avaliação.
            g.color = lime
            repeat(3) { g.fillRoundRect(-23, 22 + it * 4, 30 - 6 * it, 2, 2, 2) }
            g.drawImage(ball, 11, 21, 12, 12, null)
        } finally {
            g.dispose()
        }
    }

    private fun jpeg(image: BufferedImage): ByteArray {
        val output = ByteArrayOutputStream()
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        try {
            MemoryCacheImageOutputStream(output).use { stream ->
                writer.output = stream
                val options = writer.defaultWriteParam.apply {
                    compressionMode = ImageWriteParam.MODE_EXPLICIT
                    compressionQuality = 0.92f
                }
                writer.write(null, IIOImage(image, null, null), options)
            }
        } finally {
            writer.dispose()
        }
        return output.toByteArray()
    }
}
