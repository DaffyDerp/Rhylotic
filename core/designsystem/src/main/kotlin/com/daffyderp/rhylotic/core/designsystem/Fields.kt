package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/**
 * Rhylotic's text field (DESIGN.md §6). No outlined box: a label in small caps above a recessed
 * well. Focus brightens the well and grows a 2dp accent rule from the centre. Errors tint the
 * rule and the supporting line. Same parameters as Material's OutlinedTextField where they matter.
 */
@Composable
fun RhyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    prefix: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
) {
    val interaction = remember { MutableInteractionSource() }
    val p = Rhy.palette
    val style = MaterialTheme.typography.bodyLarge.copy(color = p.ink)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.testTag("rhy-field-text").alpha(if (enabled) 1f else 0.5f),
        enabled = enabled,
        readOnly = readOnly,
        textStyle = style.merge(textStyle.copy(color = textStyle.color.takeOrElse(style))),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        visualTransformation = visualTransformation,
        interactionSource = interaction,
        cursorBrush = SolidColor(p.accent),
        // Label and help line sit inside the field's own node, so TalkBack reads them with it.
        decorationBox = { inner ->
            FieldFrame(label, supportingText, isError, interaction) {
                FieldInner(value.isEmpty(), placeholder, leadingIcon, trailingIcon, prefix, suffix, inner)
            }
        },
    )
}

/** The same field for a TextFieldValue (keeps selection and composition). */
@Composable
fun RhyTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    prefix: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
) {
    val interaction = remember { MutableInteractionSource() }
    val p = Rhy.palette
    val style = MaterialTheme.typography.bodyLarge.copy(color = p.ink)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.testTag("rhy-field-text").alpha(if (enabled) 1f else 0.5f),
        enabled = enabled,
        readOnly = readOnly,
        textStyle = style.merge(textStyle.copy(color = textStyle.color.takeOrElse(style))),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        visualTransformation = visualTransformation,
        interactionSource = interaction,
        cursorBrush = SolidColor(p.accent),
        // Label and help line sit inside the field's own node, so TalkBack reads them with it.
        decorationBox = { inner ->
            FieldFrame(label, supportingText, isError, interaction) {
                FieldInner(value.text.isEmpty(), placeholder, leadingIcon, trailingIcon, prefix, suffix, inner)
            }
        },
    )
}

private fun androidx.compose.ui.graphics.Color.takeOrElse(style: TextStyle) =
    if (this == androidx.compose.ui.graphics.Color.Unspecified) style.color else this

@Composable
private fun FieldFrame(
    label: (@Composable () -> Unit)?,
    supportingText: (@Composable () -> Unit)?,
    isError: Boolean,
    interaction: MutableInteractionSource,
    field: @Composable () -> Unit,
) {
    val p = Rhy.palette
    val focused by interaction.collectIsFocusedAsState()
    val grow by animateFloatAsState(if (focused || isError) 1f else 0f, RhyMotion.settle(), label = "rule")
    val well by animateColorAsState(
        if (focused) (if (p.dark) lift(p.sunken, 0.04f) else p.raised) else p.sunken,
        RhyMotion.snappy(), label = "well",
    )
    val ruleColor = if (isError) p.danger else p.accent
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) {
            CompositionLocalProvider(
                LocalContentColor provides if (isError) p.danger else if (focused) p.accent else p.inkSoft,
                LocalTextStyle provides Rhy.type.meta,
            ) { Box(Modifier.padding(start = 4.dp)) { label() } }
        }
        Box(
            Modifier
                .heightIn(min = 50.dp)
                .clip(RhyShapes.control)
                .background(well)
                .drawWithContent {
                    drawContent()
                    if (grow > 0f) {
                        val w = size.width * grow
                        val h = 2.dp.toPx()
                        drawLine(ruleColor, Offset((size.width - w) / 2, size.height - h / 2), Offset((size.width + w) / 2, size.height - h / 2), strokeWidth = h)
                    }
                }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            contentAlignment = Alignment.CenterStart,
        ) { field() }
        if (supportingText != null) {
            CompositionLocalProvider(
                LocalContentColor provides if (isError) p.danger else p.inkSoft,
                LocalTextStyle provides MaterialTheme.typography.bodySmall,
            ) { Box(Modifier.padding(start = 4.dp)) { supportingText() } }
        }
    }
}

/** The colour of a field's placeholder: inkSoft, which reaches 4.5:1 on the sunken well. */
fun placeholderColor(p: RhyPalette): androidx.compose.ui.graphics.Color = p.inkSoft

/** A placeholder's type: the field's own size, in italics. */
@Composable
fun placeholderStyle(): TextStyle = MaterialTheme.typography.bodyLarge.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)

@Composable
private fun FieldInner(
    empty: Boolean,
    placeholder: (@Composable () -> Unit)?,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    prefix: (@Composable () -> Unit)?,
    suffix: (@Composable () -> Unit)?,
    inner: @Composable () -> Unit,
) {
    val p = Rhy.palette
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (leadingIcon != null) CompositionLocalProvider(LocalContentColor provides p.inkSoft) { Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { leadingIcon() } }
        if (prefix != null) CompositionLocalProvider(LocalContentColor provides p.inkSoft, LocalTextStyle provides MaterialTheme.typography.bodyLarge) { prefix() }
        // The placeholder sits on the typed text's first baseline, so the cursor stands on the same
        // line as the words it will replace (a two-line field centred the placeholder below it).
        androidx.compose.ui.layout.Layout(
            content = {
                // The field itself carries "rhy-field-text" too (a caller's own tag, given first,
                // wins there); this inner copy is what screen-level tests find in the unmerged tree.
                Box(Modifier.layoutId("inner").testTag("rhy-field-text")) { inner() }
                if (empty && placeholder != null) Box(Modifier.layoutId("placeholder")) {
                    // A placeholder is often a field's only label ("Add a task"), so it reads at 4.5:1:
                    // inkSoft, in italics to keep it apart from typed text (DESIGN.md §3, Contrast).
                    CompositionLocalProvider(LocalContentColor provides placeholderColor(p), LocalTextStyle provides placeholderStyle()) { placeholder() }
                }
            },
            modifier = Modifier.weight(1f),
        ) { measurables, c ->
            val loose = c.copy(minWidth = 0, minHeight = 0)
            val text = measurables.first { it.layoutId == "inner" }.measure(loose)
            val hint = measurables.firstOrNull { it.layoutId == "placeholder" }?.measure(loose)
            val width = c.constrainWidth(maxOf(text.width, hint?.width ?: 0))
            val textBase = text[androidx.compose.ui.layout.FirstBaseline]
            val hintBase = hint?.get(androidx.compose.ui.layout.FirstBaseline) ?: androidx.compose.ui.layout.AlignmentLine.Unspecified
            val aligned = hint != null && textBase != androidx.compose.ui.layout.AlignmentLine.Unspecified && hintBase != androidx.compose.ui.layout.AlignmentLine.Unspecified
            // Without baselines to go by, both are centred, as before.
            val hintShift = if (aligned) textBase - hintBase else 0
            val top = minOf(0, hintShift)
            val content = maxOf(text.height, (hint?.height ?: 0) + hintShift) - top
            val height = c.constrainHeight(if (aligned) content else maxOf(text.height, hint?.height ?: 0))
            layout(width, height) {
                if (aligned) {
                    val y = (height - content) / 2 - top
                    text.place(0, y)
                    hint!!.place(0, y + hintShift)
                } else {
                    text.place(0, (height - text.height) / 2)
                    hint?.place(0, (height - hint.height) / 2)
                }
            }
        }
        if (suffix != null) CompositionLocalProvider(LocalContentColor provides p.inkSoft, LocalTextStyle provides MaterialTheme.typography.bodyLarge) { suffix() }
        if (trailingIcon != null) CompositionLocalProvider(LocalContentColor provides p.inkSoft) { trailingIcon() }
    }
}
