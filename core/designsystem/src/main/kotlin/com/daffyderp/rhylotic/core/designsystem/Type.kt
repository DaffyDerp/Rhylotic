package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.model.FontChoice

/**
 * Bundled typefaces (SIL Open Font License; notices in assets/licenses). DESIGN.md §2.
 *
 * Literata is the variable font with optical-size (`opsz` 7–72) and weight axes. Each optical
 * size gets its own family: display sizes use high-contrast, tightly fitted letterforms, text
 * sizes the sturdier, more open cut that reads well at 17sp.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
object RhyFonts {
    private fun literata(opsz: Float): FontFamily {
        fun cut(weight: Int, italic: Boolean) = Font(
            if (italic) R.font.literata_italic_variable else R.font.literata_variable,
            FontWeight(weight),
            if (italic) FontStyle.Italic else FontStyle.Normal,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.Setting("opsz", opsz),
            ),
        )
        return FontFamily(
            listOf(300, 400, 500, 600, 700).flatMap { listOf(cut(it, false), cut(it, true)) },
        )
    }

    /** Text optical size: reading, body, small caps. */
    val Literata = literata(12f)

    /** Titles from about 18 to 30sp. */
    val LiterataTitle = literata(24f)

    /** Display: large screen titles and the wordmark. */
    val LiterataDisplay = literata(60f)

    val WorkSans = FontFamily(
        Font(R.font.work_sans_regular, FontWeight.Normal),
        Font(R.font.work_sans_medium, FontWeight.Medium),
        Font(R.font.work_sans_semibold, FontWeight.SemiBold),
    )
    val PlexMono = FontFamily(
        Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
        Font(R.font.ibm_plex_mono_italic, FontWeight.Normal, FontStyle.Italic),
        Font(R.font.ibm_plex_mono_bold, FontWeight.Bold),
    )
}

fun FontChoice.family(): FontFamily = when (this) {
    FontChoice.SERIF -> RhyFonts.Literata
    FontChoice.SANS -> RhyFonts.WorkSans
    FontChoice.MONO -> RhyFonts.PlexMono
}

/** OpenType features (DESIGN.md §2). */
object RhyFeatures {
    /** Old-style, proportional figures sit inside running text like lowercase letters. */
    const val READING = "kern, liga, onum, pnum"

    /** True small caps for metadata: lower and capital letters both become small capitals. */
    const val SMALL_CAPS = "kern, smcp, c2sc, lnum, tnum"

    /** Tabular lining figures, so columns of numbers line up. */
    const val TABULAR = "kern, lnum, tnum"
}

/** Trims the extra space above the first and below the last line, so text sits on its grid. */
private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)

/** Rhylotic's own text roles, beyond what Material's Typography has names for. */
@Immutable
data class RhyType(
    /** Note body in reading mode: 1.6 leading, old-style figures. */
    val reading: TextStyle,
    /** Dates, counts, folder names: true small caps, lightly tracked. */
    val meta: TextStyle,
    /** Section labels above groups of rows. */
    val overline: TextStyle,
    /** Quiet asides and captions, in italic. */
    val caption: TextStyle,
    /** Numbers in tables and totals. */
    val figures: TextStyle,
    /** The large title at the top of a screen. */
    val display: TextStyle,
    /** Inline and block code. */
    val mono: TextStyle,
)

internal fun rhyType(body: FontFamily) = RhyType(
    reading = TextStyle(fontFamily = body, fontSize = 17.5.sp, lineHeight = 28.sp, fontFeatureSettings = RhyFeatures.READING),
    meta = TextStyle(fontFamily = RhyFonts.Literata, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 18.sp, letterSpacing = 0.06.em, fontFeatureSettings = RhyFeatures.SMALL_CAPS, lineHeightStyle = Trim),
    overline = TextStyle(fontFamily = RhyFonts.WorkSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.12.em, lineHeightStyle = Trim),
    caption = TextStyle(fontFamily = RhyFonts.Literata, fontStyle = FontStyle.Italic, fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = RhyFeatures.READING),
    figures = TextStyle(fontFamily = RhyFonts.Literata, fontSize = 15.sp, lineHeight = 22.sp, fontFeatureSettings = RhyFeatures.TABULAR),
    display = TextStyle(fontFamily = RhyFonts.LiterataDisplay, fontWeight = FontWeight.Light, fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.025).em, lineHeightStyle = Trim),
    mono = TextStyle(fontFamily = RhyFonts.PlexMono, fontSize = 14.5.sp, lineHeight = 22.sp),
)

val LocalRhyType = staticCompositionLocalOf { rhyType(RhyFonts.Literata) }

/**
 * Material's roles, set in Rhylotic's scale. Display and titles are always Literata at the right
 * optical size; reading and body follow the user's font; labels are Work Sans.
 */
internal fun rhyloticTypography(body: FontFamily): Typography {
    val display = RhyFonts.LiterataDisplay
    val title = RhyFonts.LiterataTitle
    val text = RhyFonts.Literata
    val ui = RhyFonts.WorkSans
    return Typography(
        displayLarge = TextStyle(fontFamily = display, fontWeight = FontWeight.Light, fontSize = 48.sp, lineHeight = 52.sp, letterSpacing = (-0.028).em),
        displayMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.Light, fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.025).em),
        displaySmall = TextStyle(fontFamily = display, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.02).em),
        headlineLarge = TextStyle(fontFamily = title, fontWeight = FontWeight.Normal, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.018).em),
        headlineMedium = TextStyle(fontFamily = title, fontWeight = FontWeight.Normal, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.015).em),
        headlineSmall = TextStyle(fontFamily = title, fontWeight = FontWeight.Normal, fontSize = 23.sp, lineHeight = 30.sp, letterSpacing = (-0.012).em),
        titleLarge = TextStyle(fontFamily = title, fontWeight = FontWeight.Normal, fontSize = 20.sp, lineHeight = 27.sp, letterSpacing = (-0.008).em),
        titleMedium = TextStyle(fontFamily = text, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 24.sp, letterSpacing = (-0.004).em),
        titleSmall = TextStyle(fontFamily = text, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 21.sp),
        bodyLarge = TextStyle(fontFamily = body, fontSize = 17.sp, lineHeight = 27.sp, fontFeatureSettings = RhyFeatures.READING),
        bodyMedium = TextStyle(fontFamily = body, fontSize = 15.sp, lineHeight = 23.sp, fontFeatureSettings = RhyFeatures.READING),
        bodySmall = TextStyle(fontFamily = body, fontSize = 13.5.sp, lineHeight = 20.sp, fontFeatureSettings = RhyFeatures.READING),
        labelLarge = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.01.em),
        labelMedium = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 16.sp, letterSpacing = 0.02.em),
        labelSmall = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.04.em),
    )
}
