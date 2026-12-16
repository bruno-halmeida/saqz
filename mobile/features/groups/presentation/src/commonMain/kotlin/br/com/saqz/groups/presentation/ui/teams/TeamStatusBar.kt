package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.runtime.Composable

/** Retorna se o azul da tela pode cobrir o espaço da barra de status com ícones claros. */
@Composable
internal expect fun useTeamStatusBar(): Boolean
