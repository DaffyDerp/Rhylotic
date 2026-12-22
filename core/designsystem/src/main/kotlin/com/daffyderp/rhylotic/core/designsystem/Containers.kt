package com.daffyderp.rhylotic.core.designsystem

import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material3.SheetValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.selected
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

// ------------------------------------------------------------------ Scaffold and bars

/**
 * Every screen's frame: the grained canvas behind, no bar chrome. Same slots as Material's Scaffold.
 */
@Composable
fun RhyScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    content: @Composable (PaddingValues) -> Unit,
) {
    val p = Rhy.palette
    // A note's own paper (Appearance → Paper), over the grain and under the words; drawn once, by
    // the note's own scaffold, never again by one inside it.
    val paper = LocalNotePaper.current
    Scaffold(
        // Inside a frame that already painted the canvas (a place on a wide screen), don't paint a
        // second one: its grain and lamp glow would stop in a hard edge at the column's sides.
        modifier = (if (LocalCanvasPainted.current) modifier else modifier.background(p.canvas).paperGrain(p)).notePaper(paper, p),
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        containerColor = Color.Transparent,
        contentColor = p.ink,
        contentWindowInsets = contentWindowInsets,
        content = { pad -> androidx.compose.runtime.CompositionLocalProvider(LocalNotePaper provides com.daffyderp.rhylotic.core.model.NotePaper.NONE) { content(pad) } },
    )
}

/** True inside a frame that painted the canvas (paper, grain, lamp glow) itself; RhyScaffold then paints none. */
val LocalCanvasPainted = androidx.compose.runtime.staticCompositionLocalOf { false }

/** A screen's top bar: a Literata title over the canvas, bare icons, no container. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RhyTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    val p = Rhy.palette
    TopAppBar(
        title = { CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.titleLarge) { title() } },
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = { CompositionLocalProvider(LocalContentColor provides p.inkSoft) { actions() } },
        expandedHeight = rhyBarHeight(),
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = p.canvas,
            titleContentColor = p.ink,
            navigationIconContentColor = p.ink,
            actionIconContentColor = p.inkSoft,
        ),
    )
}

/**
 * The large title of a root screen: Literata Light at display size, settling into a compact
 * title as the content scrolls (DESIGN.md §6).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RhyLargeTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    val p = Rhy.palette
    val fraction = scrollBehavior?.state?.collapsedFraction ?: 0f
    val style = if (fraction > 0.5f) MaterialTheme.typography.titleLarge else Rhy.type.display
    val density = androidx.compose.ui.platform.LocalDensity.current
    LargeTopAppBar(
        // Display type caps at 1.3× the system text size; the bar itself still grows with it.
        title = {
            CompositionLocalProvider(
                LocalTextStyle provides style,
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, minOf(density.fontScale, 1.3f)),
            ) { title() }
        },
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = { CompositionLocalProvider(LocalContentColor provides p.inkSoft) { actions() } },
        collapsedHeight = rhyBarHeight(),
        expandedHeight = if (largeText()) 168.dp else 132.dp,
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.largeTopAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = p.canvas,
            titleContentColor = p.ink,
            navigationIconContentColor = p.ink,
            actionIconContentColor = p.inkSoft,
        ),
    )
}

// ------------------------------------------------------------------ Floating action

/**
 * The "ink drop": the screen's main action as an accent pill with the quill, docked above the
 * bottom inset. It narrows to a circle while scrolling down. Lists leave [Spacing.listEnd] below
 * their last item, so it never covers content at rest.
 */
@Composable
fun RhyFab(
    onClick: () -> Unit,
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .heightIn(min = 56.dp)
            .pressScale(interaction, 0.95f)
            .raisedSurface(p, RhyShapes.pill, color = p.accent, lifted = true)
            .clip(RhyShapes.pill)
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(lerp(p.accent, Color.White, 0.10f), p.accent, lerp(p.accent, Color.Black, 0.10f))))
            }
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            // Said once, whether the label is showing or the button has narrowed to its icon.
            .clearAndSetSemantics { contentDescription = text; role = Role.Button }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = p.onAccent, modifier = Modifier.size(24.dp))
        AnimatedVisibility(expanded, enter = expandHorizontally(RhyMotion.settle()) + fadeIn(), exit = shrinkHorizontally(RhyMotion.settle()) + fadeOut()) {
            Row {
                Spacer(Modifier.width(10.dp))
                Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = p.onAccent, maxLines = 1)
                Spacer(Modifier.width(6.dp))
            }
        }
    }
}

/** A small round companion to the ink drop: raised paper, ink icon. */
@Composable
fun RhySmallFab(onClick: () -> Unit, icon: ImageVector, contentDescription: String, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(48.dp)
            .pressScale(interaction, 0.92f)
            .raisedSurface(p, RhyShapes.pill, color = p.raised, lifted = true)
            .clip(RhyShapes.pill)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = p.ink, modifier = Modifier.size(22.dp))
    }
}

/** The fade under a docked action row, so text sliding beneath it softens instead of colliding. */
@Composable
fun DockFade(modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 96.dp) {
    val p = Rhy.palette
    Box(modifier.fillMaxWidth().height(height).background(Brush.verticalGradient(listOf(Color.Transparent, p.canvas.copy(alpha = 0.92f), p.canvas))))
}

// ------------------------------------------------------------------ Cards

/** A raised paper card that springs a little under the finger. */
@Composable
fun RhyCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    lifted: Boolean = false,
    color: Color = Rhy.palette.raised,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .then(if (onClick != null) Modifier.pressScale(interaction, 0.985f) else Modifier)
            .raisedSurface(p, RhyShapes.card, color = color, lifted = lifted)
            .clip(RhyShapes.card)
            .then(if (onClick != null) Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content,
    )
}

/** A soft rule for the rare place a line is truly needed. Lists use space instead. */
@Composable
fun RhyRule(modifier: Modifier = Modifier) {
    val p = Rhy.palette
    Box(modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, p.inkFaint.copy(alpha = 0.28f), p.inkFaint.copy(alpha = 0.28f), Color.Transparent))))
}

/** A section label: an overline in small capitals, the start of a group of rows. */
@Composable
fun RhySectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = Rhy.type.overline,
        color = Rhy.palette.inkSoft,
        modifier = modifier.semantics { heading() },
    )
}

// ------------------------------------------------------------------ Dialogs and sheets

/**
 * Dialogs, sheets and menus are windows of their own, which don't inherit the app root's setting that
 * shows test tags as resource ids: without it the device journeys can't find anything inside them.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun Modifier.windowTags(): Modifier = semantics { testTagsAsResourceId = true }

/**
 * A dialog: a raised card centred over a warm scrim, Literata title, quiet actions at the end.
 * Same slots as Material's AlertDialog.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RhyAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    val p = Rhy.palette
    BasicAlertDialog(onDismissRequest = onDismissRequest, modifier = Modifier.windowTags().then(modifier)) {
        Column(
            Modifier
                .widthIn(max = 440.dp)
                .raisedSurface(p, RoundedCorner24, color = if (p.dark) p.raised else p.page, lifted = true)
                .clip(RoundedCorner24)
                .paperGrain(p, vignette = false)
                .padding(start = 24.dp, end = 16.dp, top = 24.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (icon != null) CompositionLocalProvider(LocalContentColor provides p.accent) { Box(Modifier.padding(end = 8.dp)) { icon() } }
            if (title != null) {
                CompositionLocalProvider(LocalContentColor provides p.ink, LocalTextStyle provides MaterialTheme.typography.headlineSmall) {
                    Box(Modifier.padding(end = 8.dp).semantics { heading() }) { title() }
                }
            }
            if (text != null) {
                CompositionLocalProvider(LocalContentColor provides p.inkSoft, LocalTextStyle provides MaterialTheme.typography.bodyMedium) {
                    Box(Modifier.padding(end = 8.dp).weight(1f, fill = false).verticalScroll(rememberScrollState())) { text() }
                }
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (dismissButton != null) CompositionLocalProvider(LocalContentColor provides p.inkSoft, LocalDismissSlot provides true) { dismissButton() }
                CompositionLocalProvider(LocalConfirmSlot provides true) { confirmButton() }
            }
        }
    }
}

private val RoundedCorner24 = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)

/** A bottom sheet of grained paper with a short gilt grabber. Same slots as ModalBottomSheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RhySheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = Rhy.palette
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.windowTags().then(modifier),
        sheetState = sheetState,
        shape = RhyShapes.sheet,
        containerColor = if (p.dark) p.raised else p.page,
        contentColor = p.ink,
        tonalElevation = 0.dp,
        scrimColor = (if (p.dark) Color.Black else p.shadow).copy(alpha = if (p.dark) 0.55f else 0.36f),
        dragHandle = {
            Box(
                Modifier.padding(top = 12.dp, bottom = 10.dp).size(width = 36.dp, height = 4.dp)
                    .background(Brush.horizontalGradient(listOf(p.gilt.copy(alpha = 0.5f), p.gilt, p.gilt.copy(alpha = 0.5f))), RhyShapes.pill),
            )
        },
    ) {
        val height = remember { androidx.compose.runtime.mutableIntStateOf(0) }
        KeepSeated(sheetState) { height.intValue }
        Column(Modifier.fillMaxWidth().onSizeChanged { height.intValue = it.height }.paperGrain(p, vignette = false), content = content)
    }
}

/**
 * Contents that grow while their sheet is still sliding in (facts worked out off the main thread)
 * left it standing at the height it set out for, showing a quarter of itself: Material moves the
 * sheet's resting places but not a sheet already on its way. Once it is still, it goes to its place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeepSeated(state: SheetState, height: () -> Int) {
    LaunchedEffect(state) {
        var first = 0
        snapshotFlow(height).collectLatest { h ->
            if (h == 0) return@collectLatest
            if (first == 0) { first = h; return@collectLatest }
            // Still: the same offset for three frames running.
            var last = Float.NaN; var same = 0
            while (same < 3) {
                withFrameNanos { }
                val now = runCatching { state.requireOffset() }.getOrDefault(Float.NaN)
                if (now == last) same++ else same = 0
                last = now
                if (now.isNaN()) return@collectLatest
            }
            when (state.targetValue) {
                SheetValue.Hidden -> Unit
                SheetValue.Expanded -> state.expand()
                SheetValue.PartiallyExpanded -> state.partialExpand()
            }
        }
    }
}

/** A dropdown menu on raised paper, softly shadowed, with generous rows. */
@Composable
fun RhyDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = Rhy.palette
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.windowTags().then(modifier).widthIn(min = 200.dp),
        offset = offset,
        shape = RhyShapes.control,
        containerColor = p.raised,
        tonalElevation = 0.dp,
        shadowElevation = if (p.dark) 2.dp else 10.dp,
        border = if (p.dark) androidx.compose.foundation.BorderStroke(1.dp, p.edgeLight) else null,
        content = content,
    )
}

/**
 * A row of a [RhyDropdownMenu]: words in ink (Work Sans, the label face) on the menu's paper, 48 dp
 * tall at least, answering a press with a soft ink wash rather than a Material ripple. [leading]
 * holds a checkbox or an icon in a 24 dp slot; [trailing] is a quiet aside (a count, a shortcut)
 * in small caps; [danger] sets a destructive row in the danger colour; [selected] marks the current
 * choice of a pick-one menu (a sort order) in the accent, with a check at the row's end.
 */
@Composable
fun RhyMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    selected: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: String? = null,
) {
    val p = Rhy.palette
    val ink = when { danger -> p.danger; selected -> p.accent; else -> p.ink }
    RhyMenuRow(onClick, modifier.then(if (selected) Modifier.semantics { this.selected = true } else Modifier), enabled, ink) {
        if (leading != null) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides ink) { leading() }
            }
            Spacer(Modifier.width(14.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), color = ink, modifier = Modifier.weight(1f, fill = false))
        if (trailing != null || selected) Spacer(Modifier.weight(1f).widthIn(min = 16.dp))
        if (trailing != null) Text(trailing, style = Rhy.type.meta, color = p.inkSoft)
        if (selected) {
            if (trailing != null) Spacer(Modifier.width(10.dp))
            androidx.compose.material3.Icon(RhyIcons.CheckCircle, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * A menu row holding something other than words (a coloured choice pill), framed and pressed
 * like [RhyMenuItem]. Give it a [label] so TalkBack reads the row as one choice.
 */
@Composable
fun RhyMenuItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    RhyMenuRow(onClick, modifier.semantics(mergeDescendants = true) { contentDescription = label }, enabled, Rhy.palette.ink, content)
}

@Composable
private fun RhyMenuRow(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    ink: Color,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (pressed) ink.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(interaction, indication = null, enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

// ------------------------------------------------------------------ Snackbar

/** Snackbars as an "ink slip": a small dark slip in Paper, parchment in the dark themes. */
@Composable
fun RhySnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState, modifier) { data -> RhySnackbar(data) }
}

@Composable
fun RhySnackbar(data: SnackbarData) {
    val p = Rhy.palette
    val bg = if (p.dark) p.ink else lerp(p.ink, p.shadow, 0.2f)
    val fg = if (p.dark) p.canvas else p.page
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .raisedSurface(p, RhyShapes.control, color = bg, lifted = true)
            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(data.visuals.message, style = MaterialTheme.typography.labelLarge, color = fg, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        val action = data.visuals.actionLabel
        if (action != null) {
            RhyTextButton(onClick = { data.performAction() }, contentColor = if (p.dark) p.accent.let { lerp(it, Color.Black, 0.35f) } else p.giltWash) { Text(action) }
        }
    }
}

// ------------------------------------------------------------------ Shadows used by custom drawing

/** Draws the soft layered shadow by hand, for canvases that draw their own cards. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.softShadow(palette: RhyPalette, topLeft: Offset, size: Size, radius: Float) {
    if (palette.dark) return
    for (i in 1..4) {
        val spread = i * 1.6f
        drawRoundRect(
            palette.shadow.copy(alpha = 0.035f),
            topLeft = Offset(topLeft.x - spread / 2, topLeft.y + i * 1.2f),
            size = Size(size.width + spread, size.height + spread / 2),
            cornerRadius = CornerRadius(radius + spread),
        )
    }
}
