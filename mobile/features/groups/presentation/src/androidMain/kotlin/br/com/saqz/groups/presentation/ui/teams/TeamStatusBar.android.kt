package br.com.saqz.groups.presentation.ui.teams

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable
internal actual fun useTeamStatusBar(): Boolean {
    val window = LocalActivity.current?.window ?: return false
    // Durante a transição, a tela anterior pode continuar composta. Só a rota em primeiro plano controla os ícones.
    LifecycleResumeEffect(window) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val previous = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = false
        onPauseOrDispose { controller.isAppearanceLightStatusBars = previous }
    }
    return true
}
