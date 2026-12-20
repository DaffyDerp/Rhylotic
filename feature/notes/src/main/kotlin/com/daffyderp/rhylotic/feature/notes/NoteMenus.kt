package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem

/**
 * Pin and Favourite say what each does wherever both are offered, so they never read as two words
 * for one thing: a pin keeps a note in place, a star gathers it with others.
 */
internal object PinAndStar {
    const val PIN_ONE = "Keeps it at the top of its folder and on the home"
    const val PIN_MANY = "Keeps them at the top of their folders and on the home"
    const val STAR_ONE = "Gathers it in Favourites, across folders"
    const val STAR_MANY = "Gathers them in Favourites, across folders"
}

/**
 * A menu row with a quiet second line under its name (what it does), and its icon: Pin and
 * Favourite in the card menus and the chosen notes' More. TalkBack reads the name, then the line.
 */
@Composable
internal fun ExplainedMenuItem(text: String, supporting: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    RhyMenuItem("$text. $supporting", onClick = onClick, modifier = modifier) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        // Narrow enough that the line wraps at a word rather than widening the menu to the screen.
        Column(Modifier.widthIn(max = 260.dp).padding(vertical = 6.dp)) {
            Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), color = p.ink)
            Text(supporting, style = Rhy.type.caption.copy(fontSize = 13.sp, lineHeight = 17.sp), color = p.inkSoft)
        }
    }
}

/** A plain menu row with its icon, as every row of the card menus has one. */
@Composable
internal fun IconMenuItem(text: String, icon: ImageVector, onClick: () -> Unit, danger: Boolean = false) {
    val p = Rhy.palette
    RhyMenuItem(text, onClick = onClick, danger = danger, leading = { Icon(icon, contentDescription = null, tint = if (danger) p.danger else p.inkSoft, modifier = Modifier.size(20.dp)) })
}
