package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.ThemeChoice

/** The spacing scale (DESIGN.md §8). Every screen uses these steps, so rhythm stays consistent. */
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
    /** About 66 characters of reading text: the measure for long text on wide screens. */
    val readingWidth: Dp = 620.dp,
    /** Gap between cards in a list. */
    val cardGap: Dp = 10.dp,
    /** Room left under the last item, so a floating button never covers content. */
    val listEnd: Dp = 112.dp,
)

val LocalSpacing = staticCompositionLocalOf { Spacing() }

/** Corner radii (DESIGN.md §8). */
@Immutable
object RhyShapes {
    val small = RoundedCornerShape(8.dp)
    val control = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(18.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val pill = RoundedCornerShape(percent = 50)
}

private val RhyloticShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

fun ThemeChoice.isDark(systemDark: Boolean): Boolean = palette(systemDark).dark

fun ThemeChoice.palette(systemDark: Boolean): RhyPalette = when (this) {
    ThemeChoice.LIGHT -> PaperPalette
    ThemeChoice.DARK -> InkPalette
    ThemeChoice.NIGHT -> LamplightPalette
    ThemeChoice.SEPIA -> SepiaPalette
    ThemeChoice.SLATE -> SlatePalette
    ThemeChoice.FOREST -> ForestPalette
    ThemeChoice.MIDNIGHT -> MidnightPalette
    ThemeChoice.CONTRAST -> HighContrastPalette
    ThemeChoice.SYSTEM -> if (systemDark) InkPalette else PaperPalette
}

/** The palettes a theme choice can show: one, or Paper and Ink for Follow system. */
fun ThemeChoice.palettes(): List<RhyPalette> = if (this == ThemeChoice.SYSTEM) listOf(PaperPalette, InkPalette) else listOf(palette(false))

/** The palette for [theme] with the accent chosen for it in [accents] (theme name to accent name). */
fun ThemeChoice.palette(systemDark: Boolean, accents: Map<String, String>): RhyPalette =
    palette(systemDark).let { it.withAccent(accents[it.name]) }

@Composable
fun RhyloticTheme(
    theme: ThemeChoice = ThemeChoice.LIGHT,
    font: FontChoice = FontChoice.SERIF,
    /** Theme name to the accent chosen for it (Settings → Appearance → Accent). */
    accents: Map<String, String> = emptyMap(),
    content: @Composable () -> Unit,
) {
    val palette = theme.palette(isSystemInDarkTheme(), accents)
    val scheme = remember(palette) { palette.scheme() }
    val family = font.family()
    val type = remember(family) { rhyType(family) }
    val typography = remember(family) { rhyloticTypography(family) }
    CompositionLocalProvider(
        LocalSpacing provides Spacing(),
        LocalRhyPalette provides palette,
        LocalRhyType provides type,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = RhyloticShapes) {
            CompositionLocalProvider(LocalContentColor provides palette.ink, content = content)
        }
    }
}

object Rhy {
    val spacing: Spacing
        @Composable get() = LocalSpacing.current
    val palette: RhyPalette
        @Composable get() = LocalRhyPalette.current
    val type: RhyType
        @Composable get() = LocalRhyType.current
}
