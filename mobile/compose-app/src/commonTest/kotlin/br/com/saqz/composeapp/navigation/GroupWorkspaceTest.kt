package br.com.saqz.composeapp.navigation

import androidx.compose.material.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import br.com.saqz.designsystem.theme.SaqzTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class GroupWorkspaceTest {
    @Test
    fun detailHighlightsGroupsAndCanSwitchDirectlyToFinance() = runComposeUiTest {
        val selected = mutableListOf<String>()
        setContent {
            SaqzTheme {
                GroupWorkspace(authenticated = true, financeVisible = true, onSelect = { selected += it }) {
                    Text("Vôlei de quinta")
                }
            }
        }

        onNodeWithText("Vôlei de quinta").assertIsDisplayed()
        onNodeWithText("Grupos").assertIsSelected()
        onNodeWithText("Financeiro").performClick()
        onNodeWithText("Início").performClick()
        runOnIdle { assertEquals(listOf("financeiro", "inicio"), selected) }
    }

    @Test
    fun ordinaryMemberAndGuestOnlySeeTheAvailableDestinations() = runComposeUiTest {
        val authenticated = mutableStateOf(true)
        setContent {
            SaqzTheme {
                GroupWorkspace(authenticated.value, financeVisible = false, onSelect = {}) {
                    Text("Vôlei de quinta")
                }
            }
        }

        onNodeWithText("Grupos").assertIsSelected()
        onNodeWithText("Financeiro").assertDoesNotExist()
        runOnIdle { authenticated.value = false }
        onNodeWithText("Grupos").assertDoesNotExist()
        onNodeWithText("Perfil").assertDoesNotExist()
    }
}
