package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One note's appearance kept in its front matter: line spacing (`line-height:`) and paper (`paper:`) with font, size and width. */
class NoteAppearanceTest {
    @Test fun lineSpacingAndPaperAreReadFromTheFrontMatter() {
        val md = "---\nline-height: Airy\npaper: laid\n---\nThe quay at dusk."
        val a = NoteLooks.appearance(md)
        assertEquals(LineSpacing.AIRY, a.lineSpacing)
        assertEquals(NotePaper.LAID, a.paper)
        assertFalse(a.isDefault)
        // An unknown word is ignored, not guessed at.
        assertEquals(NoteAppearance.NONE, NoteLooks.appearance("---\nline-height: huge\npaper: vellum\n---\nx"))
    }

    @Test fun choosingThemWritesTheirKeysAndNormalRemovesThem() {
        val body = "The quay at dusk."
        val styled = NoteLooks.setAppearance(body, NoteAppearance(lineSpacing = LineSpacing.TIGHT, paper = NotePaper.COTTON))
        assertTrue(styled, styled.startsWith("---\n") && "line-height: tight" in styled && "paper: cotton" in styled && styled.endsWith(body))
        assertEquals(NoteAppearance(lineSpacing = LineSpacing.TIGHT, paper = NotePaper.COTTON), NoteLooks.appearance(styled))
        // Normal lines and no paper are the app's own: they leave no key behind.
        val plain = NoteLooks.setAppearance(styled, NoteAppearance(lineSpacing = LineSpacing.NORMAL, paper = NotePaper.NONE))
        assertFalse(plain, "line-height" in plain || "paper:" in plain)
        assertTrue(NoteAppearance(lineSpacing = LineSpacing.NORMAL, paper = NotePaper.NONE).isDefault)
    }

    @Test fun otherKeysAndTheWordsStayAsTheyWere() {
        val md = "---\nstatus: Draft\nfont: sans\n---\nThe quay at dusk."
        val out = NoteLooks.setAppearance(md, NoteLooks.appearance(md).copy(paper = NotePaper.LAID))
        assertTrue(out, "status: Draft" in out && "font: sans" in out && "paper: laid" in out && out.endsWith("The quay at dusk."))
    }
}
