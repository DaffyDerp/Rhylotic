package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The one New note the dock offers everywhere: its words, its four ways in order, and what each starts. */
class NewNotePrimaryTest {
    @Test fun newNoteOffersFourWaysInAFixedOrderAndEachStartsItsOwn() {
        val calls = mutableListOf<String>()
        val p = newNoteDockPrimary(
            onNew = { calls += "new" },
            onVoice = { calls += "voice" },
            onPhoto = { calls += "photo" },
            onTemplate = { calls += "template" },
            onCapture = { calls += "capture" },
        )
        assertEquals("New note", p.label)
        assertSame(RhyIcons.Quill, p.icon)
        assertEquals("More ways to start a note", p.waysLabel)
        assertEquals(listOf("Voice note", "Photo", "From template", "Quick capture"), p.ways.map { it.label })
        assertEquals(listOf(RhyIcons.Mic, RhyIcons.Camera, RhyIcons.Copy, RhyIcons.Scan), p.ways.map { it.icon })
        assertEquals(listOf(null, null, null, "Scan text or a code, or jot a task"), p.ways.map { it.hint })
        p.onClick()
        p.ways.forEach { it.start() }
        assertEquals(listOf("new", "voice", "photo", "template", "capture"), calls)
    }
}
