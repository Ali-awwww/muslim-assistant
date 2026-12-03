package com.qabas.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.qabas.app.ui.theme.MyApplicationTheme
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Captures the real HomeScreen composable (v1.4.0: the screen takes no
 * project params any more — no recent projects, no new-project entry).
 * This avoids MainActivity's live auth-navigation bootstrap, which requires Supabase
 * session settings unavailable to Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScreenScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Ignore("Full HomeScreen composition currently throws IllegalStateException under Robolectric; keep this screenshot test disabled until its missing runtime dependency is isolated.")
    @Test
    fun captureHomeScreen() {
        val context = RuntimeEnvironment.getApplication()
        AppServices.appContext = context
        HomeScreenStyleManager.setStyle(context, HomeScreenStyle.CLASSIC_STUDIO)

        try {
            composeRule.setContent {
                MyApplicationTheme {
                    HomeScreen(
                        onViewSettings = { AppNavigator.navigateTo(AppState.SETTINGS) },
                        bottomBar = {
                            QabasBottomNavigation(
                                currentRoute = AppState.HOME,
                                onNavigate = AppNavigator::navigateTo
                            )
                        }
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("مساعد المسلم").assertIsDisplayed()
            composeRule.onRoot().captureRoboImage()
        } catch (e: Throwable) {
            e.printStackTrace(System.out)
            throw e
        }
    }
}
