package com.daffyderp.rhylotic.feature.notes

import java.time.LocalDate

/**
 * The blank page's "Try a sample note": a short note that shows, by being one, what a note can
 * hold (headings, bold and italics, a list, tasks with a date, a link, a tag) and says where the
 * guides are. It is an ordinary note: change it, or move it to the trash, as you like.
 */
object SampleNote {
    const val TITLE = "Welcome to Rhylotic"

    fun body(today: LocalDate): String = """
        A short tour. Change anything here, then move this note to the trash whenever you like.

        ## Writing
        Switch between **Write** and **Read** at the top. Two stars make **bold**, underscores make _italics_, and a line that starts with # is a heading.

        ## Lists and tasks
        - A line that starts with a dash is a list. Enter continues it.
        - [ ] A checkbox is a task: it shows in Tasks.
        - [ ] Try the sample note [due:: $today]

        ## Links and tags
        Type two square brackets to link another note, like [[Ideas]]; tap the link to make that note. Write #getting-started to tag this one.

        Every feature has a short guide in Settings → Help.
    """.trimIndent()
}
