package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.ThemeChoice

/** A 4dp-based spacing scale used by every screen, so rhythm stays consistent. */
@Immutable
data class Spacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp,
    /** Side margin of every screen. */
    val gutter: Dp = 20.dp,
    /** Readable line length cap for long text on wide screens. */
    val readingWidth: Dp = 640.dp,
)

val LocalSpacing = staticCompositionLocalOf { Spacing() }

private val RhyloticShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

fun ThemeChoice.isDark(systemDark: Boolean): Boolean = when (this) {
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK, ThemeChoice.NIGHT -> true
    ThemeChoice.SYSTEM -> systemDark
}

@Composable
fun RhyloticTheme(
    theme: ThemeChoice = ThemeChoice.LIGHT,
    font: FontChoice = FontChoice.SERIF,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val scheme = when (theme) {
        ThemeChoice.LIGHT -> PaperScheme
        ThemeChoice.DARK -> InkScheme
        ThemeChoice.NIGHT -> NightGardenScheme
        ThemeChoice.SYSTEM -> if (systemDark) InkScheme else PaperScheme
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalSpacing provides Spacing()) {
        MaterialTheme(
            colorScheme = scheme,
            typography = rhyloticTypography(font.family()),
            shapes = RhyloticShapes,
            content = content,
        )
    }
}

object Rhy {
    val spacing: Spacing
        @Composable get() = LocalSpacing.current
}
