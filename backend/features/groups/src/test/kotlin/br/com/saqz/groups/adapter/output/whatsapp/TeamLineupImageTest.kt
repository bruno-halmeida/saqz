package br.com.saqz.groups.adapter.output.whatsapp

import br.com.saqz.groups.application.communication.WhatsAppTeamLineup.Player
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TeamLineupImageTest {
    private val teams = (1..3).associateWith { listOf("Ângela", "Bia Souza", "Caio", "Diogo", "Érica", "Léo").map { Player(it) } }

    @Test
    fun `desenha a foto da pessoa certa mesmo com homonimos e usa iniciais se a foto for invalida`() {
        val red = BufferedImage(40, 60, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until red.height) for (x in 0 until red.width) red.setRGB(x, y, Color.RED.rgb)
        val bytes = ByteArrayOutputStream().also { ImageIO.write(red, "jpeg", it) }.toByteArray()
        val players = listOf(Player("Ana", bytes), Player("Ana", byteArrayOf(1, 2)))
        val jpeg = TeamLineupImage.render("Grupo", "Horário", "Local", mapOf(1 to players))
        val image = ImageIO.read(jpeg.inputStream())
        val photo = Color(image.getRGB(103, 473))
        assertTrue(photo.red > 200 && photo.green < 40)
        assertTrue(Color(image.getRGB(607, 473)).blue > 120)
    }

    @Test
    fun `gera JPEG com cabecalho e duas colunas de jogadores`() {
        val bytes = TeamLineupImage.render("Vôlei do CERET", "Qui, 17 dez · 20h", "CERET · Quadra 2", teams)
        assertEquals(0xff, bytes[0].toInt() and 0xff)
        assertEquals(0xd8, bytes[1].toInt() and 0xff)
        val image = ImageIO.read(bytes.inputStream())
        assertEquals(1080 to 1764, image.width to image.height)
        val background = Color(image.getRGB(20, 20))
        assertTrue(background.blue > 200 && background.red < 20)
        for (column in listOf(74..499, 578..1003)) {
            val hasNames = (460..615).any { y -> column.any { x -> Color(image.getRGB(x, y)).green < 100 } }
            assertTrue(hasNames, "Coluna sem jogadores em $column")
        }
    }

    @Test
    fun `quebra nomes extensos nas duas colunas e reserva novas linhas para grupo e local`() {
        val players = teams + (1 to listOf("W".repeat(80), "Bruno", "Camila", "Diego", "Ana Helena de Albuquerque Prado").map { Player(it) })
        val image = ImageIO.read(
            TeamLineupImage.render(
                "Vôlei do CERET de quarta à noite com famílias", "Qua, 27 mai · 20h30",
                "Centro Esportivo do Trabalhador · Quadra de vôlei municipal 2", players,
            ).inputStream(),
        )
        assertEquals(1080, image.width)
        assertTrue(image.height > 1650)
    }
}
