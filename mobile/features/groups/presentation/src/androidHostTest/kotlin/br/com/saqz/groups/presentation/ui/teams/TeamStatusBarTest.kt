package br.com.saqz.groups.presentation.ui.teams

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23], application = Application::class)
class TeamStatusBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun restoresStatusBarIconsWhenTheRoutePausesOrLeavesComposition() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        val visible = mutableStateOf(true)
        val window = compose.activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        compose.runOnUiThread {
            owner.lifecycle.currentState = Lifecycle.State.STARTED
            controller.isAppearanceLightStatusBars = true
        }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (visible.value) useTeamStatusBar()
            }
        }
        compose.runOnIdle {
            assertTrue(controller.isAppearanceLightStatusBars)
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            assertFalse(controller.isAppearanceLightStatusBars)
            owner.lifecycle.currentState = Lifecycle.State.STARTED
            assertTrue(controller.isAppearanceLightStatusBars)
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            assertFalse(controller.isAppearanceLightStatusBars)
            visible.value = false
        }
        compose.runOnIdle { assertTrue(controller.isAppearanceLightStatusBars) }
    }
}
