package br.com.saqz.composeapp.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import br.com.saqz.access.navigation.AccessRoute
import br.com.saqz.composeapp.resources.Res
import br.com.saqz.composeapp.resources.saqz_serve
import br.com.saqz.composeapp.resources.web_login_tagline
import br.com.saqz.composeapp.shell.SaqzShellHomeTab
import br.com.saqz.composeapp.shell.SaqzShellGroupsTab
import br.com.saqz.composeapp.shell.ShellTabBar
import br.com.saqz.composeapp.shell.shellNavItems
import br.com.saqz.designsystem.SaqzOrganizerTheme
import br.com.saqz.designsystem.SaqzSideNav
import br.com.saqz.designsystem.saqzViewport
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.presentation.navigation.GroupsRoute
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** A navegação fica fora do conteúdo para manter a pilha e os formulários ao redimensionar. */
@Composable
internal fun WebWorkspace(
    route: NavKey?,
    authenticated: Boolean,
    financeVisible: Boolean,
    selected: String,
    onSelect: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    val viewport = saqzViewport()
    val login = !authenticated && route is AccessRoute
    val dashboard = route is SaqzShellDestination || route is GroupsRoute.Details
    val wide = viewport.sideMenu
    val colors = SaqzTheme.colors
    Row(Modifier.fillMaxSize().background(if (login) colors.surface else colors.background)) {
        if (wide && authenticated && (dashboard || route is GroupsRoute.WhatsApp)) {
            val items = shellNavItems(financeVisible)
            SaqzOrganizerTheme {
                SaqzSideNav(items, selected.takeIf { id -> items.any { it.id == id } } ?: SaqzShellHomeTab, onSelect)
            }
        } else if (wide && login) {
            Column(
                modifier = Modifier.fillMaxWidth(0.47f).fillMaxHeight().background(colors.primary),
                verticalArrangement = Arrangement.Bottom,
            ) {
                val large = viewport.columns
                Text(
                    stringResource(Res.string.web_login_tagline),
                    modifier = Modifier.padding(horizontal = if (large) 40.dp else 24.dp, vertical = 32.dp),
                    style = SaqzTheme.typography.display.copy(
                        fontSize = if (large) 44.sp else 28.sp,
                        lineHeight = if (large) 52.sp else 36.sp,
                    ),
                    color = colors.onPrimary,
                )
                Image(
                    painterResource(Res.drawable.saqz_serve),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                )
            }
        }
        val limit = when {
            login -> 500.dp
            dashboard && viewport.columns -> 1320.dp
            else -> 800.dp
        }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            val spacing = if (wide && dashboard) Modifier.padding(horizontal = 20.dp, vertical = 12.dp) else Modifier
            Box(Modifier.widthIn(max = limit).fillMaxSize().then(spacing)) { content() }
        }
    }
}

/** O detalhe continua na aba Grupos e conserva o caminho de volta de quem veio pelo Início. */
@Composable
internal fun GroupWorkspace(
    authenticated: Boolean,
    financeVisible: Boolean,
    onSelect: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        if (authenticated) ShellTabBar(shellNavItems(financeVisible), SaqzShellGroupsTab, onSelect)
    }
}
