package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * Expected values come from running Libraries 2's own code (tools/l2_expand.js on the
 * legacy bundle) with the same inputs and clock, so imported templates fill identically.
 */
class TemplateEngineTest {
    private val now = LocalDateTime.of(2026, 12, 18, 14, 5)
    private fun x(text: String, title: String = "", answers: Map<String, String> = emptyMap()) = TemplateEngine.expand(text, title, answers, now)

    @Test fun matchesLibraries2Output() {
        assertEquals("Friday, December 18, 2026", x("{{date}}").text)
        assertEquals("Sat 19 Dec 26 at 2:05 PM", x("{{date+1:ddd D MMM YY}} at {{time}}").text)
        assertEquals("Dec 12", x("{{date - 6:MMM D}}").text)
        assertEquals("Hi, see you.", x("Hi **{{ask:Name}}**, see you.").text)
        assertEquals("| Meeting | A\\|B |", x("| Meeting | {{ask:Meeting}} |", answers = mapOf("meeting" to "A|B")).text)
        assertEquals("Question:?", x("Question: {{ask:Why}}?").text)
        assertEquals(" day", x("_{{ask:Mood}}_ day").text)
        assertEquals("Due 2026-12-18", x("Due {{DATE:YYYY-MM-DD}}").text)
        val c = x("Notes on {{title}}.\n- {{cursor}}\n- {{cursor}}", title = "Moss")
        assertEquals("Notes on Moss.\n- \n- ", c.text)
        assertEquals(17, c.cursor)
        assertNull(x("{{date}}").cursor)
    }

    @Test fun questionsAreCollectedOnceInOrder() {
        assertEquals(listOf("Meeting", "Where"), TemplateEngine.questions("{{ask:Meeting}} {{ask: meeting }}", "{{ask:Where}} {{date}}"))
    }

    @Test fun fillUsesAnswersPropsAndFallsBackToTheName() {
        val meeting = BuiltInTemplates.byId("b:meeting")!!
        assertEquals(listOf("Meeting"), meeting.questions)
        val f = TemplateEngine.fill(meeting, mapOf("Meeting" to "Seed swap"), now)
        assertEquals("Seed swap Dec 18", f.title)
        assertTrue(f.body.startsWith("---\ndate: 2026-12-18\n---\n| Meeting | Seed swap |"))
        assertEquals("1. ", f.body.substring(f.cursor!! - 3, f.cursor!!))
        // Unanswered: the title falls back to the template's name, the body leaves no gap marks.
        val blank = TemplateEngine.fill(meeting, emptyMap(), now)
        assertEquals("Meeting notes", blank.title)
        assertTrue("| Meeting | |" in blank.body || "| Meeting |  |" in blank.body)
    }

    @Test fun everyBuiltInFillsCleanly() {
        assertEquals(36, BuiltInTemplates.all.size)
        for (t in BuiltInTemplates.all) {
            val f = TemplateEngine.fill(t, t.questions.associateWith { "X" }, now)
            assertTrue(t.name, "{{" !in f.body && "{{" !in f.title)
            assertTrue(t.name, f.title.isNotBlank())
        }
    }

    @Test fun templatesRoundTripThroughNotes() {
        val t = NoteTemplate("n1", "Daily page", "One page a day", "{{date:YYYY-MM-DD}}", "## Today\n- {{cursor}}\n", props = mapOf("mood" to ""))
        val back = TemplateEngine.fromNote("n1", "Daily page", TemplateEngine.toNoteBody(t))
        assertEquals(t, back)
        // A plain note in the Templates folder is a template with just a body.
        assertEquals("Hello", TemplateEngine.fromNote("n2", "Plain", "Hello").body)
    }

    @Test fun searchLooksAtNameCategoryAndKeywords() {
        val hits = BuiltInTemplates.all.filter { it.matches("minutes") }.map { it.name }
        assertEquals(listOf("Meeting notes"), hits)
    }
}
