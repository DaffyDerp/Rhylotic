package com.daffyderp.rhylotic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.daffyderp.rhylotic.core.database.TagCount
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.NoteSummary
import kotlinx.coroutines.flow.flowOf
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.feature.notes.EditorState
import com.daffyderp.rhylotic.feature.notes.NotesListState

/** Fixed content for screenshots. Times are relative to now so labels read "2h", "3d" and so on. */
object SampleData {
    private val now = System.currentTimeMillis()
    private const val H = 3_600_000L

    val folders = listOf(
        Folder("f1", "Novel drafts", null, 0, now),
        Folder("f2", "Reading", null, 0, now),
        Folder("f3", "Letters", null, 0, now),
    )

    val body = """
        # The crossing
        Mara takes the **night ferry** to the island. See [[Character notes]] and [[Harbour research|the harbour]].

        ## To do
        - [x] Cut the prologue
        - [ ] Rename *Calloway* in chapter 2
        - [ ] Check the March tide tables

        > Every draft is a map of an island you have not found yet.

        | Scene | Words | Status |
        | --- | --- | --- |
        | The quay | 2,400 | Revised |
        | The crossing | 3,100 | Draft |

        ```
        target: 1,000 words a day
        ```
    """.trimIndent()

    val notes = listOf(
        Note("n1", "The crossing", body, null, emptyList(), pinned = true, favorite = false, createdAt = now - 90 * H, updatedAt = now - 2 * H, inlineTags = listOf("novel")),
        Note("n2", "Letters to send", "Thank the editor at Harbour Review for her notes. Write to Aunt May about the move. Thank-you note to the harbour museum for the ferry photographs.", null, listOf("people"), false, false, now - 30 * H, now - 5 * H),
        Note("n3", "Character notes", "- Mara Quinn, the ferry pilot's daughter\n- Tom Calloway, harbourmaster\n- Edie, who keeps the lighthouse\n- The ferryman (never named)", null, emptyList(), false, false, now - 200 * H, now - 26 * H, inlineTags = listOf("novel", "research")),
        Note("n4", "Reading notes: The Name of the Rose", "Adso's account of the library; the labyrinth as a map of the world's knowledge.", null, emptyList(), false, false, now - 400 * H, now - 80 * H),
        Note("n5", "", "What if the ferry never comes back for her? Scribbled on the bus home.", null, emptyList(), false, false, now - 500 * H, now - 300 * H),
        Note("n6", "Harbour research", "Spring tides come around the equinox. In winter the last ferry leaves the quay at ten.", null, emptyList(), false, false, now - 900 * H, now - 900 * H),
    )

    val summaries = notes.map {
        NoteSummary(it.id, it.title, Markdown.preview(it.body, NoteSummary.PREVIEW_CHARS, title = it.title), it.folderId, it.pinned, it.createdAt, it.updatedAt, it.allTags)
    }

    val tags = listOf(TagCount("novel", 14), TagCount("reading", 9), TagCount("people", 4), TagCount("research", 3), TagCount("work", 2))
    val list = NotesListState(loading = false, folders = folders, sort = NoteSort.UPDATED, totalNotes = notes.size, tags = tags)
    val tagFiltered = list.copy(tagFilter = "novel")
    val searching = list.copy(query = "ferry")
    val searchResults = listOf(
        summaries[0].copy(preview = "…Mara takes the night \u0001ferry\u0002 to the island. See Character notes…"),
        summaries[2].copy(preview = "Mara Quinn, the \u0001ferry\u0002 pilot's daughter Tom Calloway, harbourmaster"),
        summaries[5].copy(title = "Ferry timetable", preview = "…the last \u0001ferry\u0002 leaves the quay at ten in winter…"),
    )
    val recent = list.copy(recentSearches = listOf("ferry", "harbour research", "letters", "#novel lighthouse"))
    val scoped = list.copy(query = "ferry", folderId = "f1", recentSearches = emptyList())
    /** Search opened with saved searches above the recent ones. */
    val searchSaved = list.copy(savedSearches = listOf("#chapter-3 has:task", "in:\"Novel drafts\" -draft", "has:comment"), recentSearches = listOf("ferry", "tide tables"))
    /** A search with operators: each shows as a removable chip; this one is saved. */
    val searchOperators = list.copy(query = "ferry #chapter-3 has:task after:2026-12-01", savedSearches = listOf("ferry #chapter-3 has:task after:2026-12-01"))
    val listLoading = NotesListState(loading = true)
    val listEmpty = NotesListState(loading = false)
    val searchNoResults = NotesListState(loading = false, query = "zeppelin", totalNotes = notes.size)

    /** Paged items for list screens; empty list for the empty and no-results states. */
    @Composable
    fun paged(items: List<NoteSummary>): LazyPagingItems<NoteSummary> =
        remember(items) {
            val done = LoadState.NotLoading(endOfPaginationReached = true)
            flowOf(PagingData.from(items, sourceLoadStates = LoadStates(done, done, done)))
        }.collectAsLazyPagingItems()

    val editorFormatted = EditorState(loading = false, note = notes[0], title = notes[0].title, body = body, tags = listOf("chapter-3"), formatted = true)
    val editorRaw = editorFormatted.copy(formatted = false)
    val editorMissing = EditorState(loading = false, missing = true)

    // ----- Daily notes: a fixed "today" so the strip looks the same every run -----
    val dailyToday: java.time.LocalDate = java.time.LocalDate.of(2026, 12, 19)
    /** Days with a note in the strip: most of this week and some of last. */
    val dailyDays: Map<java.time.LocalDate, String> = listOf(8, 10, 11, 14, 15, 17, 19).associate { java.time.LocalDate.of(2026, 12, it) to "d$it" }
    private val dailyFolder = Folder("fd", "Daily", null, 0, now)
    private fun day(d: Int, body: String, hoursAgo: Long) = NoteSummary("d$d", "2026-12-%02d".format(d), Markdown.preview(body, NoteSummary.PREVIEW_CHARS, title = ""), "fd", false, now - hoursAgo * H, now - hoursAgo * H, emptyList())
    /** The Daily folder open: its strip above the days' notes. */
    val dailyFolderList = list.copy(folders = folders + dailyFolder, folderId = "fd")
    val dailySummaries = listOf(
        day(19, "Wrote 900 words of the storm chapter before work. Mara still sounds too calm.", 2),
        day(17, "Read the tide tables for March 1962. The ferry couldn't have sailed at six.", 50),
        day(15, "Letter to the magazine editor, then an hour on character notes.", 98),
    )
    /** A daily note open in the editor: the strip under the title, the day selected. */
    val editorDaily = editorRaw.copy(
        title = "2026-12-19", tags = emptyList(),
        body = "Wrote 900 words of the storm chapter before work. Mara still sounds too calm.\n\n- [x] Back up the manuscript\n- [ ] Send the short story to Harbour Review\n\nTomorrow: the lighthouse scene, from the keeper's side.",
    )
    val backlinks = listOf(notes[2], notes[5])

    /** A believable novel-and-reading web: two clusters joined through "Character notes". */
    val web: com.daffyderp.rhylotic.core.data.WebGraph by lazy {
        val titles = listOf(
            "The crossing", "Character notes", "Harbour research", "Ferry timetable", "Mara Quinn", "Cut scenes", "Tide tables", "The lighthouse",
            "Storm of 1962", "Old drafts", "Island myths", "Selkies", "Reading list", "The Name of the Rose", "Labyrinths", "Libraries",
            "Margins", "Letters to send", "Aunt May", "Lighthouse keepers", "Readers", "Chapter outline", "Act two", "Ending ideas",
        )
        val e = listOf(0 to 1, 0 to 2, 0 to 3, 1 to 4, 1 to 21, 2 to 21, 3 to 6, 5 to 23, 0 to 5, 6 to 7, 7 to 1, 8 to 2, 9 to 5, 10 to 11,
            10 to 8, 12 to 13, 13 to 14, 14 to 15, 15 to 12, 16 to 13, 12 to 1, 17 to 18, 17 to 20, 19 to 20, 21 to 22, 22 to 23, 21 to 0)
        val deg = IntArray(titles.size).also { d -> e.forEach { (a, b) -> d[a]++; d[b]++ } }
        // Folders, as the Web colours them: the novel drafts, reading, letters and the shop.
        val folder = { i: Int -> when (i) { in 0..11, in 21..23 -> "novel"; in 12..16 -> "reading"; 17, 18 -> "letters"; else -> "shop" } }
        val folders = listOf("novel" to "Novel drafts", "reading" to "Reading", "letters" to "Letters", "shop" to "Shop")
            .map { (id, name) -> com.daffyderp.rhylotic.core.data.WebFolder(id, name, null) }
        // Tags, for the Web's filter: research for the novel, characters, myths.
        val tags = { i: Int -> when (i) { 2, 3, 6, 8, 19 -> listOf("research"); 1, 4 -> listOf("characters"); 10, 11 -> listOf("myths"); else -> emptyList() } }
        com.daffyderp.rhylotic.core.data.WebGraph(
            titles.mapIndexed { i, t -> com.daffyderp.rhylotic.core.data.WebNode("w$i", t, deg[i], folder(i), tags(i), folders.first { it.id == folder(i) }.name) },
            e, folders = folders,
        )
    }
    /** Research notes in Novel drafts: the Web's filter in force. */
    val webFilter = com.daffyderp.rhylotic.core.data.WebFilter(folderIds = setOf("novel"), tags = setOf("research"))
    fun webLoaded() = com.daffyderp.rhylotic.feature.web.WebLoad.Loaded(web, com.daffyderp.rhylotic.feature.web.layoutFor(web).apply { settle() })

    /** Notes with no links yet, newest first: the lonely-notes ring. */
    val webLonely = listOf("Packing list", "A dream about the sea", "Overheard on the bus", "Gift ideas", "Recipe: fish stew")
        .mapIndexed { i, t -> com.daffyderp.rhylotic.core.data.WebNode("lone$i", t, 0) }
    fun webLoadedLonely() = com.daffyderp.rhylotic.feature.web.WebLoad.Loaded(web, com.daffyderp.rhylotic.feature.web.layoutFor(web).apply { settle() }, webLonely)
    /** First lines for the long-press preview, as the repository would give them. */
    val webPreviews = mapOf(
        "w3" to "The morning boat leaves at seven, the evening one at six. In winter only the morning boat runs, and not in a gale.",
        "lone1" to "Woke with the sound of the sea still in my ears.",
    )

    val yourTemplates = listOf(
        com.daffyderp.rhylotic.core.model.NoteTemplate("t1", "Scene card", "Setting, point of view and what changes", "{{ask:Scene}}", "## {{ask:Scene}}\n"),
        com.daffyderp.rhylotic.core.model.NoteTemplate("t2", "Interview notes", "Who, where, what they remembered", "{{ask:Who}} {{date:MMM D}}", ""),
    )
    val editorTemplate = EditorState(
        loading = false,
        note = notes[0].copy(id = "t1", title = "Scene card", folderId = com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID),
        title = "Scene card",
        body = "---\nnew-title: {{ask:Scene}}\ndescription: Setting, point of view and what changes\n---\n## {{ask:Scene}}\nDrafted {{date:MMM D}} · {{cursor}}\n\n| POV | Words | Chapter |\n| --- | --- | --- |\n| | | |\n",
    )
    val editorFromTemplate: EditorState by lazy {
        val f = com.daffyderp.rhylotic.core.model.TemplateEngine.fill(
            com.daffyderp.rhylotic.core.model.BuiltInTemplates.byId("b:decision")!!, mapOf("What needs deciding?" to "First or third person"),
            java.time.LocalDateTime.of(2026, 12, 18, 9, 30),
        )
        EditorState(loading = false, note = notes[0].copy(id = "d1", title = f.title, body = f.body), title = f.title, body = f.body, formatted = true)
    }

    // ---- Collections ----
    val books: com.daffyderp.rhylotic.core.model.NoteCollection by lazy {
        val c = com.daffyderp.rhylotic.core.model.CollectionStarters.build("books")
        val finished = c.field("finished on")!!.id
        c.copy(views = c.views + com.daffyderp.rhylotic.core.model.CollectionStarters.view("vcal", com.daffyderp.rhylotic.core.model.ViewType.CALENDAR, "Finished", c.fields, date = finished) +
            com.daffyderp.rhylotic.core.model.CollectionStarters.view("vlist", com.daffyderp.rhylotic.core.model.ViewType.LIST, "List", c.fields))
    }
    private val bookItems: List<com.daffyderp.rhylotic.core.data.CollectionItem> by lazy {
        listOf(
            "The Name of the Rose" to "status: Finished\nauthor: Umberto Eco\nrating: 5\ngenre: [Fiction, Mystery]\nfinished on: 2026-12-04\ncover: att:harbour",
            "Labyrinths" to "status: Reading\nauthor: Jorge Luis Borges\nrating: 4.5\ngenre: [Fiction]\nprogress: 60",
            "Middlemarch" to "status: Want to read\nauthor: George Eliot\ngenre: [Fiction]",
            "On Writing" to "status: Finished\nauthor: Stephen King\nrating: 4\ngenre: [Non-fiction, Biography]\nfinished on: 2026-12-11",
            "Piranesi" to "status: Reading\nauthor: Susanna Clarke\nrating: 4\ngenre: [Fantasy]\nprogress: 25",
            "The Elements of Style" to "status: Stopped\nauthor: Strunk and White\ngenre: [Non-fiction]",
            "A Wizard of Earthsea" to "status: Finished\nauthor: Ursula K. Le Guin\nrating: 5\ngenre: [Fantasy]\nfinished on: 2026-12-18",
        ).mapIndexed { i, (t, fm) ->
            val body = "---\n$fm\n---\nNotes on $t."
            com.daffyderp.rhylotic.core.data.CollectionItem(notes[0].copy(id = "b$i", title = t, body = body), com.daffyderp.rhylotic.core.model.Props.read(body))
        }
    }
    fun collection(viewType: com.daffyderp.rhylotic.core.model.ViewType, empty: Boolean = false): com.daffyderp.rhylotic.feature.notes.CollectionUi {
        val c = books.copy(view = books.views.first { it.type == viewType }.id)
        return com.daffyderp.rhylotic.feature.notes.CollectionUi.Ready(
            com.daffyderp.rhylotic.core.data.CollectionState(com.daffyderp.rhylotic.core.model.Folder("fb", "Books", null, 0, 0), c, if (empty) emptyList() else bookItems),
        )
    }
    /** The books table filtered to what's being read or finished with 4 stars or more. */
    fun filteredCollection(viewType: com.daffyderp.rhylotic.core.model.ViewType = com.daffyderp.rhylotic.core.model.ViewType.TABLE, noMatch: Boolean = false): com.daffyderp.rhylotic.feature.notes.CollectionUi {
        val v0 = books.views.first { it.type == viewType }
        val status = books.fields.first { it.key == "status" }; val rating = books.fields.first { it.key == "rating" }
        val filters = if (noMatch) listOf(com.daffyderp.rhylotic.core.model.FilterSpec(status.id, "is", "Stopped"), com.daffyderp.rhylotic.core.model.FilterSpec(rating.id, "gte", "5"))
        else listOf(com.daffyderp.rhylotic.core.model.FilterSpec(status.id, "not", "Want to read"), com.daffyderp.rhylotic.core.model.FilterSpec(rating.id, "gte", "4"))
        val c = com.daffyderp.rhylotic.core.model.CollectionEdits.updateView(books.copy(view = v0.id), v0.copy(filters = filters))
        return com.daffyderp.rhylotic.feature.notes.CollectionUi.Ready(com.daffyderp.rhylotic.core.data.CollectionState(com.daffyderp.rhylotic.core.model.Folder("fb", "Books", null, 0, 0), c, bookItems))
    }
    val trashed: List<com.daffyderp.rhylotic.core.model.Note> by lazy {
        val now = notes[0].updatedAt
        listOf(
            notes[3].copy(id = "x1", trashedAt = now - 3_600_000L),
            notes[4].copy(id = "x2", trashedAt = now - 2 * 86_400_000L),
            notes[1].copy(id = "x3", title = "Old shopping list", body = "- [x] eggs\n- [x] bread", folderId = null, trashedAt = now - 9 * 86_400_000L),
        )
    }
    val editorItem: EditorState by lazy {
        val b = bookItems[1].note
        EditorState(loading = false, note = b, title = b.title, body = b.body, formatted = true)
    }

    // ---- Tasks ----
    val tasks: List<com.daffyderp.rhylotic.core.model.TaskItem> by lazy {
        val bills = "- [ ] Pay rent [due:: 2027-01-01] [repeat:: every month] [id:: rent02]\n  - [ ] Check balance\n  - [x] Transfer\n- [x] Pay rent [due:: 2026-12-01] [repeat:: every month] [done:: 2026-12-16] [next:: rent02] [id:: rent01]"
        val research = "- [ ] Ask the harbour museum about the 1962 ferry [due:: 2026-12-16] [priority:: high] [id:: muse01]\n- [ ] Order the 1962 tide almanac [due:: 2026-12-18 14:00] [id:: tide01]\n- [ ] Book the library reading [due:: 2026-12-19] [priority:: medium] [id:: read01]\n- [ ] Find a map of the island's lighthouses [id:: map001]"
        val novel = "- [ ] Back up the manuscript [due:: 2026-12-18 08:30] [repeat:: every 3 days] [remind:: at due] [id:: backup]\n- [ ] Send the short story to Harbour Review [due:: 2026-12-22] [id:: story1]\n- [ ] Outline act two [due:: 2027-01-09] [priority:: low] [id:: act002]"
        com.daffyderp.rhylotic.core.model.Tasks.extract("t1", "Bills", null, bills) +
            com.daffyderp.rhylotic.core.model.Tasks.extract("t2", "Harbour research", null, research) +
            com.daffyderp.rhylotic.core.model.Tasks.extract("t3", "The crossing", null, novel)
    }
}
