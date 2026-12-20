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
        Folder("f1", "Garden journal", null, 0, now),
        Folder("f2", "Reading", null, 0, now),
        Folder("f3", "Letters", null, 0, now),
    )

    val body = """
        # The north bed
        Moved the **foxgloves** to the shade by the wall. See [[Seed list]] and [[Frost dates|last frost]].

        ## To do
        - [x] Turn the compost
        - [ ] Order *Digitalis* seed
        - [ ] Mend the gate

        > The garden is a love song, a duet between a human being and Mother Nature.

        | Plant | Sown | Spacing |
        | --- | --- | --- |
        | Foxglove | March | 45 cm |
        | Sweet pea | April | 15 cm |

        ```
        water: 2x weekly
        ```
    """.trimIndent()

    val notes = listOf(
        Note("n1", "The north bed", body, null, emptyList(), pinned = true, favorite = false, createdAt = now - 90 * H, updatedAt = now - 2 * H, inlineTags = listOf("garden")),
        Note("n2", "Letters to send", "Write to Aunt May about the move. Thank-you note for the knife sharpening customers.", null, listOf("people"), false, false, now - 30 * H, now - 5 * H),
        Note("n3", "Seed list", "- Foxglove\n- Sweet pea\n- Nasturtium (trailing)\n- Calendula", null, emptyList(), false, false, now - 200 * H, now - 26 * H, inlineTags = listOf("garden", "spring")),
        Note("n4", "Reading notes: The Name of the Rose", "Adso's account of the library; the labyrinth as a map of the world's knowledge.", null, emptyList(), false, false, now - 400 * H, now - 80 * H),
        Note("n5", "", "A thought with no title yet, scribbled on the bus home.", null, emptyList(), false, false, now - 500 * H, now - 300 * H),
        Note("n6", "Frost dates", "Last frost around mid-April. First frost early October.", null, emptyList(), false, false, now - 900 * H, now - 900 * H),
    )

    val summaries = notes.map {
        NoteSummary(it.id, it.title, Markdown.preview(it.body, NoteSummary.PREVIEW_CHARS, title = it.title), it.folderId, it.pinned, it.createdAt, it.updatedAt, it.allTags)
    }

    val tags = listOf(TagCount("garden", 14), TagCount("reading", 9), TagCount("people", 4), TagCount("spring", 3), TagCount("work", 2))
    val list = NotesListState(loading = false, folders = folders, sort = NoteSort.UPDATED, totalNotes = notes.size, tags = tags)
    val tagFiltered = list.copy(tagFilter = "garden")
    val searching = list.copy(query = "foxglove")
    val searchResults = listOf(
        summaries[0].copy(preview = "…Moved the \u0001foxgloves\u0002 to the shade by the wall. See Seed list…"),
        summaries[2].copy(preview = "\u0001Foxglove\u0002 Sweet pea Nasturtium (trailing) Calendula"),
        summaries[5].copy(title = "Foxglove care", preview = "…keep \u0001foxgloves\u0002 out of full sun after June…"),
    )
    val recent = list.copy(recentSearches = listOf("foxglove", "frost dates", "letters", "#garden moss"))
    val scoped = list.copy(query = "foxglove", folderId = "f1", recentSearches = emptyList())
    /** Search opened with saved searches above the recent ones. */
    val searchSaved = list.copy(savedSearches = listOf("#chapter-3 has:task", "in:\"Novel drafts\" -draft", "has:comment"), recentSearches = listOf("ferry", "tide tables"))
    /** A search with operators: each shows as a removable chip; this one is saved. */
    val searchOperators = list.copy(query = "ferry #chapter-3 has:task after:2026-12-01", savedSearches = listOf("ferry #chapter-3 has:task after:2026-12-01"))
    val listLoading = NotesListState(loading = true)
    val listEmpty = NotesListState(loading = false)
    val searchNoResults = NotesListState(loading = false, query = "lavender", totalNotes = notes.size)

    /** Paged items for list screens; empty list for the empty and no-results states. */
    @Composable
    fun paged(items: List<NoteSummary>): LazyPagingItems<NoteSummary> =
        remember(items) {
            val done = LoadState.NotLoading(endOfPaginationReached = true)
            flowOf(PagingData.from(items, sourceLoadStates = LoadStates(done, done, done)))
        }.collectAsLazyPagingItems()

    val editorFormatted = EditorState(loading = false, note = notes[0], title = notes[0].title, body = body, tags = listOf("north-bed"), formatted = true)
    val editorRaw = editorFormatted.copy(formatted = false, canUndo = true)
    val editorMissing = EditorState(loading = false, missing = true)
    val backlinks = listOf(notes[2], notes[5])

    /** A believable garden-and-reading web: two clusters joined through "Seed list". */
    val web: com.daffyderp.rhylotic.core.data.WebGraph by lazy {
        val titles = listOf(
            "The north bed", "Seed list", "Frost dates", "Foxglove care", "Sweet pea trial", "Compost", "Wall border", "Herb spiral",
            "Rain log", "Tool shed", "Pond notes", "Quillwort", "Reading list", "The Name of the Rose", "Labyrinths", "Libraries",
            "Margins", "Letters to send", "Aunt May", "Knife sharpening", "Customers", "Spring plan", "Bulbs", "Mulch",
        )
        val e = listOf(0 to 1, 0 to 2, 0 to 3, 1 to 4, 1 to 21, 2 to 21, 3 to 6, 5 to 23, 0 to 5, 6 to 7, 7 to 1, 8 to 2, 9 to 5, 10 to 11,
            10 to 8, 12 to 13, 13 to 14, 14 to 15, 15 to 12, 16 to 13, 12 to 1, 17 to 18, 17 to 20, 19 to 20, 21 to 22, 22 to 23, 21 to 0)
        val deg = IntArray(titles.size).also { d -> e.forEach { (a, b) -> d[a]++; d[b]++ } }
        // Folders, as the Web colours them: the garden journal, reading, letters and the shop.
        val folder = { i: Int -> when (i) { in 0..11, in 21..23 -> "garden"; in 12..16 -> "reading"; 17, 18 -> "letters"; else -> "shop" } }
        com.daffyderp.rhylotic.core.data.WebGraph(titles.mapIndexed { i, t -> com.daffyderp.rhylotic.core.data.WebNode("w$i", t, deg[i], folder(i)) }, e)
    }
    fun webLoaded() = com.daffyderp.rhylotic.feature.web.WebLoad.Loaded(web, com.daffyderp.rhylotic.feature.web.layoutFor(web).apply { settle() })

    val yourTemplates = listOf(
        com.daffyderp.rhylotic.core.model.NoteTemplate("t1", "Plant card", "Sowing, spacing and where it went", "{{ask:Plant}}", "## {{ask:Plant}}\n"),
        com.daffyderp.rhylotic.core.model.NoteTemplate("t2", "Knife job", "Customer, blade, work done, price", "{{ask:Customer}} {{date:MMM D}}", ""),
    )
    val editorTemplate = EditorState(
        loading = false,
        note = notes[0].copy(id = "t1", title = "Plant card", folderId = com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID),
        title = "Plant card",
        body = "---\nnew-title: {{ask:Plant}}\ndescription: Sowing, spacing and where it went\n---\n## {{ask:Plant}}\nSown {{date:MMM D}} · {{cursor}}\n\n| Sown | Spacing | Bed |\n| --- | --- | --- |\n| | | |\n",
    )
    val editorFromTemplate: EditorState by lazy {
        val f = com.daffyderp.rhylotic.core.model.TemplateEngine.fill(
            com.daffyderp.rhylotic.core.model.BuiltInTemplates.byId("b:decision")!!, mapOf("What needs deciding?" to "Which shed to buy"),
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
            "The Name of the Rose" to "status: Finished\nauthor: Umberto Eco\nrating: 5\ngenre: [Fiction, Mystery]\nfinished on: 2026-12-04\ncover: att:fern",
            "Labyrinths" to "status: Reading\nauthor: Jorge Luis Borges\nrating: 4.5\ngenre: [Fiction]\nprogress: 60",
            "The Overstory" to "status: Want to read\nauthor: Richard Powers\ngenre: [Fiction]",
            "Braiding Sweetgrass" to "status: Finished\nauthor: Robin Wall Kimmerer\nrating: 4\ngenre: [Non-fiction, Biography]\nfinished on: 2026-12-11",
            "Piranesi" to "status: Reading\nauthor: Susanna Clarke\nrating: 4\ngenre: [Fantasy]\nprogress: 25",
            "The Hidden Life of Trees" to "status: Stopped\nauthor: Peter Wohlleben\ngenre: [Non-fiction]",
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
        val shop = "- [ ] Sharpen the paring knife for Mrs. Ortiz [due:: 2026-12-16] [priority:: high] [id:: knife1]\n- [ ] Order whetstone 1000/6000 [due:: 2026-12-18 14:00] [id:: stone1]\n- [ ] Post the holiday hours [due:: 2026-12-19] [priority:: medium] [id:: hours1]\n- [ ] Update the price list [id:: price1]"
        val garden = "- [ ] Water the ferns [due:: 2026-12-18 08:30] [repeat:: every 3 days] [remind:: at due] [id:: fern01]\n- [ ] Order seed catalogue [due:: 2026-12-22] [id:: seed01]\n- [ ] Plan the north bed [due:: 2027-01-09] [priority:: low] [id:: bed001]"
        com.daffyderp.rhylotic.core.model.Tasks.extract("t1", "Bills", null, bills) +
            com.daffyderp.rhylotic.core.model.Tasks.extract("t2", "Sotera Works", null, shop) +
            com.daffyderp.rhylotic.core.model.Tasks.extract("t3", "The north bed", null, garden)
    }
}
