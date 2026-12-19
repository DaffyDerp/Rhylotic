package com.daffyderp.rhylotic.core.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CaptureRepositoryTest : RepoTestBase() {
    private val attachments by lazy { AttachmentRepository(ApplicationProvider.getApplicationContext(), db) }
    private val capture by lazy { CaptureRepository(repo, attachments, TasksRepository(db, repo)) }

    @Test fun titlesComeFromSubjectOrFirstLine() {
        assertEquals("Shopping" to "eggs\nmilk", CaptureRepository.split("Shopping\neggs\nmilk", null))
        assertEquals("Article" to "https://x.y/a", CaptureRepository.split("https://x.y/a", "Article"))
        val long = "This is a very long first line that keeps going well past the point where a title should stop being a title"
        val (t, b) = CaptureRepository.split(long, null)
        assertTrue(t, t.endsWith("…") && t.length <= 81 && !t.contains("title should"))
        assertEquals(long, b)
    }

    @Test fun attachmentsAreStoredAndLinked() = runBlocking {
        val id = capture.saveNote("Knife intake\nMrs. Ortiz, paring knife", null, listOf(
            Captured("photo.jpg", "image/jpeg", byteArrayOf(1, 2, 3)),
            Captured("voice.m4a", "audio/mp4", byteArrayOf(4, 5), durationMs = 42_000),
            Captured("receipt.pdf", "application/pdf", byteArrayOf(6)),
        ))!!
        val n = repo.getNote(id)!!
        assertEquals("Knife intake", n.title)
        val lines = n.body.split("\n\n")
        assertEquals("Mrs. Ortiz, paring knife", lines[0])
        assertTrue(lines[1], Regex("""^!\[photo]\(att:[\w-]+\)$""").matches(lines[1]))
        assertTrue(lines[2], Regex("""^\[🎙 Voice note, 0:42]\(att:[\w-]+\)$""").matches(lines[2]))
        assertTrue(lines[3], lines[3].startsWith("[📎 receipt.pdf](att:"))
        val attId = Regex("""att:([\w-]+)""").find(lines[1])!!.groupValues[1]
        assertEquals(3L, attachments.file(attId)!!.length())
    }

    @Test fun emptyCapturesSaveNothingAndVoiceOnlyGetsATitle() = runBlocking {
        assertNull(capture.saveNote("  ", null, emptyList()))
        val id = capture.saveNote("", null, listOf(Captured("v.m4a", "audio/mp4", byteArrayOf(1), 5_000)))!!
        assertEquals("Voice note", repo.getNote(id)!!.title)
        assertTrue(capture.saveTask("Call\nthe supplier", null))
        assertEquals("Call the supplier", TasksRepository(db, repo).tasks.first().single().text)
    }
}
