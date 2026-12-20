package com.daffyderp.rhylotic.feature.settings

import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.DataContainerOwner
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.family
import com.daffyderp.rhylotic.core.designsystem.palette
import com.daffyderp.rhylotic.core.designsystem.palettes
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.testTag
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * @param extraSections slot for sections owned by other features (updates, import),
 * so this module doesn't depend on them.
 */
@Composable
fun SettingsScreen(
    versionName: String,
    onBack: (() -> Unit)?,
    extraSections: @Composable () -> Unit = {},
    /** Under the fonts in Appearance: the app icon picker (the app owns the icons). */
    appearanceExtra: @Composable () -> Unit = {},
    /** Above Appearance: Help and Customise. */
    leadingSections: @Composable () -> Unit = {},
) {
    val data = (LocalContext.current.applicationContext as DataContainerOwner).data
    val settings by data.settings.settings.collectAsState(initial = UserSettings())
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    SettingsContent(
        settings = settings,
        versionName = versionName,
        onBack = onBack,
        onTheme = { t -> scope.launch { data.settings.setTheme(t) } },
        onFont = { f -> scope.launch { data.settings.setFont(f) } },
        onAccent = { theme, accent -> scope.launch { data.settings.setAccent(theme, accent) } },
        extraSections = extraSections,
        appearanceExtra = appearanceExtra,
        leadingSections = leadingSections,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(
    settings: UserSettings,
    versionName: String,
    onBack: (() -> Unit)? = {},
    onTheme: (ThemeChoice) -> Unit = {},
    onFont: (FontChoice) -> Unit = {},
    /** A theme (its palette's name) and the accent chosen for it. */
    onAccent: (theme: String, accent: String) -> Unit = { _, _ -> },
    extraSections: @Composable () -> Unit = {},
    appearanceExtra: @Composable () -> Unit = {},
    leadingSections: @Composable () -> Unit = {},
) {
    val s = Rhy.spacing
    RhyScaffold(
        topBar = {
            RhyTopBar(
                title = { Text("Settings") },
                navigationIcon = { onBack?.let { b -> IconButton(onClick = b) { Icon(RhyIcons.Back, contentDescription = "Back") } } },
)
        },
) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = s.gutter, vertical = s.md),
            verticalArrangement = Arrangement.spacedBy(s.xl),
        ) {
            leadingSections()
            com.daffyderp.rhylotic.core.designsystem.SettingsCard("Appearance") {
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                Text("Each theme is drawn on its own, not inverted. Follow system uses Paper by day and Ink at night.", style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.caption, color = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.inkSoft)
                // Three abreast (each a live miniature of its theme); at large text, two by two so each name fits.
                val perRow = if (com.daffyderp.rhylotic.core.designsystem.largeText()) 2 else 3
                // Each swatch at most a phone's size: on a tablet the grid keeps together at the start.
                val gridMax = SwatchMaxWidth * 3 + s.sm * 2
                Column(Modifier.widthIn(max = gridMax).testTag("theme-grid"), verticalArrangement = Arrangement.spacedBy(s.md)) {
                    ThemeChoice.entries.chunked(perRow).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(s.sm), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { t -> ThemeSwatch(t, selected = settings.theme == t, accents = settings.custom.accents, onClick = { onTheme(t) }, modifier = Modifier.weight(1f)) }
                            // A short last row keeps its swatches the size of the others.
                            repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(s.sm))
                AccentPicker(settings, onAccent)
                Spacer(Modifier.height(s.sm))
                Text("Reading font", style = MaterialTheme.typography.titleSmall)
                Text("For note text. Headings always use Literata.", style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.caption, color = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.inkSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(s.sm), modifier = Modifier.fillMaxWidth()) {
                    FontChoice.entries.forEach { f ->
                        FontSpecimen(f, selected = settings.font == f, onClick = { onFont(f) }, modifier = Modifier.weight(1f))
                    }
                }
                appearanceExtra()
            }
            extraSections()
            // The colophon, as at the back of a book.
            Column(Modifier.fillMaxWidth().padding(vertical = s.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(s.xs)) {
                com.daffyderp.rhylotic.core.designsystem.RhyWordmark(style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.display.copy(fontSize = 30.sp, lineHeight = 34.sp))
                Text("Version $versionName", style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.meta, color = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.inkSoft)
                Text(
                    "Your notes stay on this phone. The only network use is checking for app updates.",
                    style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.caption, color = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.inkSoft,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun Section(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    val s = Rhy.spacing
    Column(verticalArrangement = Arrangement.spacedBy(s.sm)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
    }
}


/** A miniature of a theme: its ground, a note card with two lines of text and an accent, its name. */
@Composable
private fun ThemeSwatch(theme: ThemeChoice, selected: Boolean, accents: Map<String, String> = emptyMap(), onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ui = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    // A live preview: the theme's own ground, card, type and the accent chosen for it.
    val palettes = theme.palettes().map { it.withAccent(accents[it.name]) }
    val haptics = com.daffyderp.rhylotic.core.designsystem.rememberHaptics()
    Column(
        modifier.selectable(selected, role = androidx.compose.ui.semantics.Role.RadioButton) { haptics.tick(); onClick() }.testTag("theme-${theme.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().then(if (com.daffyderp.rhylotic.core.designsystem.largeText()) Modifier.height(96.dp) else Modifier.aspectRatio(0.78f))
                .border(if (selected) 2.dp else 1.dp, if (selected) ui.accent else ui.inkFaint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(3.dp).clip(RoundedCornerShape(9.dp)),
        ) {
            val w = size.width; val h = size.height
            palettes.forEachIndexed { i, p ->
                val clip = androidx.compose.ui.graphics.Path().apply {
                    if (palettes.size == 1) addRect(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
                    else if (i == 0) { moveTo(0f, 0f); lineTo(w, 0f); lineTo(0f, h); close() } else { moveTo(w, 0f); lineTo(w, h); lineTo(0f, h); close() }
                }
                clipPath(clip) {
                    drawRect(p.canvas)
                    // The theme's atmosphere, as its windows have it: a lamp's pool of light, a vignette.
                    if (p.glow > 0f) drawRect(androidx.compose.ui.graphics.Brush.radialGradient(listOf(p.glowColor.copy(alpha = p.glow), androidx.compose.ui.graphics.Color.Transparent), center = androidx.compose.ui.geometry.Offset(w / 2, 0f), radius = w))
                    if (p.vignette > 0f) drawRect(androidx.compose.ui.graphics.Brush.radialGradient(0.55f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = p.vignette * 0.8f), center = androidx.compose.ui.geometry.Offset(w / 2, h * 0.45f), radius = maxOf(w, h) * 0.75f))
                    val card = androidx.compose.ui.geometry.Rect(w * 0.12f, h * 0.18f, w * 0.88f, h * 0.62f)
                    drawRoundRect(p.raised, card.topLeft, card.size, androidx.compose.ui.geometry.CornerRadius(w * 0.06f))
                    drawRoundRect(p.ink, androidx.compose.ui.geometry.Offset(card.left + w * 0.08f, card.top + h * 0.07f), androidx.compose.ui.geometry.Size(card.width * 0.6f, h * 0.035f), androidx.compose.ui.geometry.CornerRadius(4f))
                    drawRoundRect(p.inkSoft.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset(card.left + w * 0.08f, card.top + h * 0.15f), androidx.compose.ui.geometry.Size(card.width * 0.8f, h * 0.025f), androidx.compose.ui.geometry.CornerRadius(4f))
                    drawRoundRect(p.inkSoft.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset(card.left + w * 0.08f, card.top + h * 0.21f), androidx.compose.ui.geometry.Size(card.width * 0.55f, h * 0.025f), androidx.compose.ui.geometry.CornerRadius(4f))
                    // A selected row's wash under the card, then the accent's primary pill.
                    drawRoundRect(p.accentWash, androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.74f), androidx.compose.ui.geometry.Size(w * 0.30f, h * 0.12f), androidx.compose.ui.geometry.CornerRadius(h))
                    drawRoundRect(p.accent, androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.74f), androidx.compose.ui.geometry.Size(w * 0.38f, h * 0.12f), androidx.compose.ui.geometry.CornerRadius(h))
                }
            }
        }
        Text(theme.label, style = MaterialTheme.typography.labelMedium, color = if (selected) ui.accent else ui.ink, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/**
 * The current theme's curated accents as ink-well dots, its own first; the chosen one ringed and
 * named. Follow system offers the accents of the theme it shows now. Each accent is contrast-checked
 * against its theme (PaletteContrastTest), so any choice keeps text and buttons readable.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPicker(settings: UserSettings, onAccent: (String, String) -> Unit) {
    val ui = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val base = settings.theme.palette(androidx.compose.foundation.isSystemInDarkTheme())
    val chosen = settings.custom.accents[base.name] ?: base.accentName
    val haptics = com.daffyderp.rhylotic.core.designsystem.rememberHaptics()
    Text("Accent", style = MaterialTheme.typography.titleSmall)
    Text("For ${base.name}: the colour of the one main action and of what's chosen. Now ${chosen}.", style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.caption, color = ui.inkSoft)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.md), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), modifier = Modifier.testTag("accent-picker")) {
        base.accents.forEach { a ->
            val on = a.name == chosen
            Column(
                Modifier.widthIn(min = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { haptics.tick(); onAccent(base.name, a.name) }
                    .padding(vertical = 6.dp, horizontal = 4.dp)
                    .testTag("accent-${a.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // The accent drawn on the theme's own page, as it will be seen: a ring when chosen.
                androidx.compose.foundation.Canvas(Modifier.size(40.dp)) {
                    val r = size.minDimension / 2
                    drawCircle(base.page, r)
                    drawCircle(a.accent, r * 0.62f)
                    if (on) drawCircle(ui.ink, r - 1.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    else drawCircle(ui.inkFaint.copy(alpha = 0.5f), r - 0.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) // faint-ok: the ring around an unchosen accent, a mark
                }
                Text(a.name, style = MaterialTheme.typography.labelMedium, color = if (on) ui.ink else ui.inkSoft, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** Where a specimen's "Aa" baseline sits below the card's padding, and the room kept under it (deeper than any face's descent). */
private val SpecimenBaseline = 32.dp
private val SpecimenDescent = 10.dp

/** A theme swatch is never much wider than three abreast on a phone: a tablet's wide card would blow the miniatures up. */
private val SwatchMaxWidth = 104.dp

/** A font as a specimen: "Aa" set in it, and its name. */
@Composable
private fun FontSpecimen(font: FontChoice, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ui = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val haptics = com.daffyderp.rhylotic.core.designsystem.rememberHaptics()
    Column(
        modifier
            .border(if (selected) 2.dp else 1.dp, if (selected) ui.accent else ui.inkFaint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ui.accentWash.copy(alpha = 0.5f) else androidx.compose.ui.graphics.Color.Transparent)
            .selectable(selected, role = androidx.compose.ui.semantics.Role.RadioButton) { haptics.tick(); onClick() }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The specimen is a picture of the face: it stays its size; the name below grows with text.
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1f)) {
            // Each face sits differently in its line box, so the box is set from the baseline: every
            // card's "Aa" on one baseline, and every name below on one baseline too.
            Text(
                "Aa", fontFamily = font.family(), fontSize = 28.sp, lineHeight = 34.sp, color = ui.ink,
                modifier = Modifier.paddingFromBaseline(top = SpecimenBaseline, bottom = SpecimenDescent),
            )
        }
        Text(font.label, style = MaterialTheme.typography.labelMedium, color = if (selected) ui.accent else ui.inkSoft)
    }
}
