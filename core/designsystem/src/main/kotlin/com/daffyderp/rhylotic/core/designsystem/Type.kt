package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.model.FontChoice

/**
 * Bundled typefaces (SIL Open Font License; notices in assets/licenses).
 * Each file holds the Latin, Latin Extended and Vietnamese subsets.
 */
object RhyFonts {
    val Literata = FontFamily(
        Font(R.font.literata_regular, FontWeight.Normal),
        Font(R.font.literata_italic, FontWeight.Normal, FontStyle.Italic),
        Font(R.font.literata_semibold, FontWeight.SemiBold),
        Font(R.font.literata_bold, FontWeight.Bold),
    )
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

/**
 * Display and headline styles always use the serif for a literary voice; the
 * reading/body styles follow the user's font choice. Line heights are generous
 * (about 1.5x for body) because this is an app for reading and writing prose.
 */
internal fun rhyloticTypography(body: FontFamily): Typography {
    val serif = RhyFonts.Literata
    val ui = RhyFonts.WorkSans
    return Typography(
        displayLarge = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 52.sp, lineHeight = 60.sp, letterSpacing = (-0.02).em),
        displayMedium = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 40.sp, lineHeight = 48.sp, letterSpacing = (-0.015).em),
        displaySmall = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = (-0.01).em),
        headlineLarge = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 30.sp, lineHeight = 38.sp),
        headlineMedium = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 26.sp, lineHeight = 34.sp),
        headlineSmall = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 30.sp),
        titleLarge = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 21.sp, lineHeight = 28.sp),
        titleMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.005.em),
        titleSmall = TextStyle(fontFamily = body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.01.em),
        bodyLarge = TextStyle(fontFamily = body, fontSize = 17.sp, lineHeight = 27.sp),
        bodyMedium = TextStyle(fontFamily = body, fontSize = 15.sp, lineHeight = 22.sp),
        bodySmall = TextStyle(fontFamily = body, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.01.em),
        labelLarge = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.02.em),
        labelMedium = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.04.em),
        labelSmall = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.06.em),
    )
}
