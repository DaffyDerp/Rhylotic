package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.settings.SettingsContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings shows the version the APK was built as, the same one GitHub Releases names. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VersionNameTest {
    @get:Rule val compose = createComposeRule()

    @Test fun versionNameFollowsTheBuildNumber() {
        assertEquals("0.1.${BuildConfig.VERSION_CODE}", BuildConfig.VERSION_NAME)
    }

    @Test fun settingsShowsTheRealVersion() {
        compose.setContent { RhyloticTheme { SettingsContent(UserSettings(), versionName = BuildConfig.VERSION_NAME) } }
        compose.onNodeWithText("Version ${BuildConfig.VERSION_NAME}").performScrollTo().assertExists()
    }
}
