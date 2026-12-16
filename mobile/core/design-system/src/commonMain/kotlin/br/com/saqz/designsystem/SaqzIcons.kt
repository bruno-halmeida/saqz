package br.com.saqz.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.theme.SaqzTheme
import com.composables.icons.lucide.ArrowDownLeft
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Banknote
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.CircleX
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.CreditCard
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Megaphone
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Phone
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trash
import com.composables.icons.lucide.User
import com.composables.icons.lucide.UserPlus
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Wallet
import com.composables.icons.lucide.X

/**
 * Mapa de conceito → glifo. O desenho vem da Lucide, que é o que o próprio export
 * indica ("standardizes on Lucide as the closest CDN match"); os paths que moravam
 * aqui eram transcrição dos SVGs inline dos protótipos, não um conjunto de ícones.
 *
 * O que **é** decisão nossa e por isso continua neste arquivo: qual glifo representa
 * cada ideia do Saqz. `Pin` é `map-pin` porque local de jogo é endereço, não alfinete
 * de fixar; `Home` é `house` porque a Lucide renomeou `home` em 1.0. Onde não há
 * decisão a tomar, o nome é o da própria Lucide — `CircleAlert` não vira `Alert`.
 *
 * Todo glifo da Lucide vem com `strokeLineWidth = 2` sobre viewport 24. O fluxo 1 pede
 * 1.8 no chevron do voltar e 3 no check do alerta de sucesso; a diferença fica, e está
 * registrada em `_exceptions` do ui-contract.json (`fluxo1.voltar` e
 * `fluxo1.alertaInline`). Reabrir os paths para acertar o traço é exatamente a
 * transcrição que o VUL-54 apagou.
 */
object SaqzIcons {
    val Home = Lucide.House
    val Calendar = Lucide.Calendar
    val Users = Lucide.Users
    val User = Lucide.User
    val Bell = Lucide.Bell
    val Search = Lucide.Search
    val Settings = Lucide.Settings
    val Megaphone = Lucide.Megaphone
    val Pin = Lucide.MapPin
    val Mail = Lucide.Mail
    val Lock = Lucide.Lock
    val Trash = Lucide.Trash
    val Eye = Lucide.Eye
    val EyeOff = Lucide.EyeOff
    val ChevronRight = Lucide.ChevronRight
    val ChevronLeft = Lucide.ChevronLeft
    val ChevronDown = Lucide.ChevronDown
    val ChevronUp = Lucide.ChevronUp
    val ArrowRight = Lucide.ArrowRight

    /** Entrada no caixa e no extrato (DEB-148). */
    val MoneyIn = Lucide.ArrowDownLeft

    /** Saída no caixa e no extrato, em vermelho (DEB-148). */
    val MoneyOut = Lucide.ArrowUpRight
    val Close = Lucide.X
    val Plus = Lucide.Plus
    val Minus = Lucide.Minus
    val Check = Lucide.Check
    val Phone = Lucide.Phone
    val Camera = Lucide.Camera
    val CircleAlert = Lucide.CircleAlert
    val CircleHelp = Lucide.CircleHelp
    val Clock = Lucide.Clock
    val CreditCard = Lucide.CreditCard

    /** Valor por jogo. */
    val Banknote = Lucide.Banknote

    /** Caixa do grupo ("O organizador já vê no caixa do grupo."). */
    val Wallet = Lucide.Wallet

    /** Prioridade dos mensalistas. */
    val Star = Lucide.Star
    val MessageSquare = Lucide.MessageSquare

    // Denunciar e bloquear (App Store 1.2): o menu de três pontos do export, a bandeira da
    // denúncia e o círculo cortado do bloqueio.
    val MoreVertical = Lucide.EllipsisVertical
    val Flag = Lucide.Flag
    val Ban = Lucide.Ban

    /** Documento: "Termos de uso" no Perfil. */
    val FileText = Lucide.FileText

    // Tela do jogo (DEB-116): menu da barra, fim do jogo, editar, colocar alguém e cancelar.
    val MoreHorizontal = Lucide.Ellipsis
    val Timer = Lucide.Timer
    val Pencil = Lucide.Pencil
    val UserPlus = Lucide.UserPlus
    val CircleX = Lucide.CircleX
    val History = Lucide.History
}

@Composable
fun SaqzIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = SaqzTheme.colors.textPrimary,
    size: Dp = 22.dp,
) = Icon(
    imageVector = icon,
    contentDescription = null,
    tint = tint,
    modifier = modifier.size(size),
)

@Preview
@Composable
private fun SaqzIconsPreview() = SaqzTheme {
    SaqzPreviewGrid {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SaqzIcon(SaqzIcons.Home)
            SaqzIcon(SaqzIcons.Calendar)
            SaqzIcon(SaqzIcons.Users)
            SaqzIcon(SaqzIcons.User)
            SaqzIcon(SaqzIcons.Bell)
            SaqzIcon(SaqzIcons.Search)
            SaqzIcon(SaqzIcons.Megaphone)
            SaqzIcon(SaqzIcons.Pin)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SaqzIcon(SaqzIcons.Mail)
            SaqzIcon(SaqzIcons.Lock)
            SaqzIcon(SaqzIcons.Trash)
            SaqzIcon(SaqzIcons.Eye)
            SaqzIcon(SaqzIcons.EyeOff)
            SaqzIcon(SaqzIcons.ChevronLeft)
            SaqzIcon(SaqzIcons.ChevronRight)
            SaqzIcon(SaqzIcons.Close)
            SaqzIcon(SaqzIcons.Plus)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SaqzIcon(SaqzIcons.Minus)
            SaqzIcon(SaqzIcons.Check)
            SaqzIcon(SaqzIcons.ArrowRight)
            SaqzIcon(SaqzIcons.Phone)
            SaqzIcon(SaqzIcons.Camera)
            SaqzIcon(SaqzIcons.CircleAlert)
            SaqzIcon(SaqzIcons.Clock)
            SaqzIcon(SaqzIcons.CreditCard)
            SaqzIcon(SaqzIcons.MessageSquare)
        }
    }
}
