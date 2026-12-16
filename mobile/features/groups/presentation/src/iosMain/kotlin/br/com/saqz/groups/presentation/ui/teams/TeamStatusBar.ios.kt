package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.runtime.Composable
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.lifecycle.compose.LifecycleResumeEffect
import platform.UIKit.UIUserInterfaceStyle

@Composable
internal actual fun useTeamStatusBar(): Boolean {
    val screen = LocalUIViewController.current
    LifecycleResumeEffect(screen) {
        // No SwiftUI, o controlador raiz escolhe a cor dos ícones. Preserve a aparência
        // do conteúdo hospedado no filho, inclusive ao abrir o compartilhamento nativo.
        val root = screen.view.window?.rootViewController ?: screen
        val previousRoot = root.overrideUserInterfaceStyle
        val previousScreen = screen.overrideUserInterfaceStyle
        if (root != screen) screen.overrideUserInterfaceStyle = screen.traitCollection.userInterfaceStyle
        root.overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
        root.setNeedsStatusBarAppearanceUpdate()
        onPauseOrDispose {
            root.overrideUserInterfaceStyle = previousRoot
            if (root != screen) screen.overrideUserInterfaceStyle = previousScreen
            root.setNeedsStatusBarAppearanceUpdate()
        }
    }
    return true
}
