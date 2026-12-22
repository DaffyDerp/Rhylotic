package com.daffyderp.rhylotic.feature.notes

/**
 * Where a guide's "Try it" takes you. The app maps each to its navigation (MainActivity), so the
 * guides stay plain data. A feature added later gets a guide here and, if it has a place of its
 * own, a target.
 */
enum class HelpTry(val label: String) {
    NEW_NOTE("Start a note"),
    SEARCH("Open search"),
    QUICK_SWITCHER("Open the quick switcher"),
    TODAY("Open today's note"),
    TEMPLATES("Choose a template"),
    TASKS("Open Tasks"),
    WEB("Open the Web"),
    CAPTURE("Open Capture"),
    VOICE("Record a voice note"),
    TRASH("Open the Trash"),
    STATISTICS("Open Statistics"),
    ATTACHMENTS("Open Attachments"),
    ACTIVITY("Open Activity"),
    SETTINGS("Open Settings"),
    CUSTOMISE("Open Customise"),
}

/** One short guide: what a feature does and the steps to use it, written from the app as it is. */
data class HelpGuide(
    val id: String,
    val area: String,
    val title: String,
    val summary: String,
    val steps: List<String>,
    val tryIt: HelpTry? = null,
    /** Other words people might search for. */
    val keywords: String = "",
)

/**
 * Every guide, grouped by area in reading order. Keep these true: each names the buttons and menu
 * items as the app shows them. HelpGuidesTest checks that every guide has steps, every area some
 * guides, and that searching finds guides by their words.
 */
object HelpGuides {
    const val WRITING = "Writing"
    const val ORGANISING = "Organising"
    const val FINDING = "Finding"
    const val PLANNING = "Tasks and days"
    const val CAPTURING = "Capturing"
    const val BOOKS = "Collections and manuscripts"
    const val SAFE = "Keeping notes safe"
    const val YOURS = "Making it yours"

    val areas = listOf(WRITING, ORGANISING, FINDING, PLANNING, CAPTURING, BOOKS, SAFE, YOURS)

    val all: List<HelpGuide> = listOf(
        // ---------------------------------------------------------------- Writing
        HelpGuide(
            "new-note", WRITING, "Start a note",
            "New note sits in the middle of the dock on every place.",
            listOf(
                "Tap New note. The first line you type is the note's title.",
                "Hold New note (or tap its chevron) for Voice note, Photo, From template or Quick capture.",
                "Notes save as you type. Back takes you to the list.",
            ),
            HelpTry.NEW_NOTE, "create write first",
        ),
        HelpGuide(
            "write-read", WRITING, "Write and Read",
            "Every note has two views: Write, where you type, and Read, the finished page.",
            listOf(
                "Use the Write / Read switch at the top of a note, or Ctrl E on a keyboard.",
                "In Write, headings, bold and lists look as they will in Read; the Markdown marks show only where the cursor is.",
                "In Read, tick a checkbox or tap a link straight from the page.",
            ),
            HelpTry.NEW_NOTE, "formatted view preview markdown",
        ),
        HelpGuide(
            "formatting", WRITING, "Format text",
            "The toolbar above the keyboard formats as you write, in plain Markdown.",
            listOf(
                "The bar scrolls sideways in three groups: words (headings, Bold, Italic, Underline, Highlight…), blocks (Quote, lists, Indent…) and things to put in (links, Table, Callout, Footnote…).",
                "Select words and tap a tool (Ctrl B, Ctrl I work too), or type **bold** and _italic_. Each tool is one Undo step; Highlight offers five colours.",
                "Bulleted list, Numbered list and Checklist start a list. Enter continues it; Enter on an empty item ends it.",
                "Quotes, dashes and ellipses become typographer's marks as you type.",
                "Arrange or hide the bar's tools in Settings → Help and customising → Customise.",
            ),
            HelpTry.NEW_NOTE, "bold italic underline highlight colour heading list bullet numbered checklist footnote callout markdown toolbar format bar smart quotes",
        ),
        HelpGuide(
            "insert", WRITING, "Insert pictures, sketches and more",
            "The Insert menu puts in what typing can't: pictures, files, recordings, sketches, maths and link cards.",
            listOf(
                "Tap + at the start of the format bar, or type / at the start of a line.",
                "Keep typing after the slash to filter: /draw finds Sketch, /tog finds Toggle section.",
                "Image, Camera and File keep a copy in the note's attachments; Audio recording records in place.",
                "Toggle section folds in Read; Maths sets a $$ block; Link card shows a web page's title.",
                "Back, Esc or deleting the slash puts the menu away.",
            ),
            HelpTry.NEW_NOTE, "slash command insert menu image photo camera file audio recording maths math latex toggle link card embed template",
        ),
        HelpGuide(
            "sketch", WRITING, "Sketch",
            "Draw straight into a note with a pen, pencil, highlighter or eraser.",
            listOf(
                "Open the Insert menu and choose Sketch.",
                "Pick a tool and one of five inks; a stylus draws thicker as you press harder. Undo and Redo step through strokes.",
                "Done puts the drawing in the note as a picture.",
                "To change it later, tap Edit sketch on its line in Write, or tap the drawing in Read.",
            ),
            HelpTry.NEW_NOTE, "draw drawing doodle pen pencil stylus handwriting picture",
        ),
        HelpGuide(
            "selection", WRITING, "Act on selected words",
            "Select words and a menu offers more than copy and paste.",
            listOf(
                "Hold a word to select it, then drag the handles.",
                "Format opens the format tools for the selection; Look up opens the dictionary; Link to a note makes it a [[link]]; Make it a task turns the line into a task.",
                "Comment adds a comment on the words; Copy as Markdown keeps their marks; Search for it looks for them in every note.",
            ),
            HelpTry.NEW_NOTE, "selection menu copy markdown comment search task link",
        ),
        HelpGuide(
            "look-up", WRITING, "Dictionary and thesaurus",
            "Definitions, examples, synonyms and opposites for a word, without the internet.",
            listOf(
                "Hold a word to select it, then choose Look up in the menu that appears (it may be behind the menu's ⋮).",
                "Each sense is numbered under its part of speech, with an example and its synonyms beneath.",
                "Tap a synonym to put it in place of the word you selected. Undo puts the word back.",
                "A word not in the dictionary offers nearby words to look up instead.",
            ),
            HelpTry.NEW_NOTE, "define definition meaning synonym antonym opposite thesaurus wordnet word",
        ),
        HelpGuide(
            "writing-tools", WRITING, "Readability and repeated words",
            "See how easy a note is to read, find its long sentences and the words you lean on.",
            listOf(
                "In a note, open More options → Note → Writing tools (or Note info → Readability and most used words).",
                "The score is Flesch reading ease: higher is easier, 60 and above suits most readers.",
                "Choose how long counts as long, then Highlight long sentences to mark them in the text; the arrows step through them.",
                "Most used words leaves out common ones; tap a word to find every place it stands.",
            ),
            HelpTry.NEW_NOTE, "readability flesch kincaid grade long sentences word frequency repeated words overused style",
        ),
        HelpGuide(
            "note-info", WRITING, "Note info",
            "Everything about one note in one place.",
            listOf(
                "In a note, open More options → Note info, the last button along the top.",
                "See when it was made and last edited, its folder and tags, its words, characters and reading time.",
                "Links out and Linked from list the notes it touches; tap one to open it. Attachments and versions are there too.",
            ),
            HelpTry.NEW_NOTE, "details properties word count reading time created edited backlinks",
        ),
        HelpGuide(
            "tables", WRITING, "Tables",
            "Make and edit tables in a grid instead of typing pipes.",
            listOf(
                "In Write, tap Table on the format bar, or type / and choose Table.",
                "Type into the cells; add or remove rows and columns in the table editor.",
                "With the cursor in a table, Table on the bar, or More options → Write → Edit table, opens it again.",
            ),
            HelpTry.NEW_NOTE, "grid columns rows",
        ),
        HelpGuide(
            "links", WRITING, "Link notes together",
            "Type [[ and a note's name to link to it. Links keep working when a note is renamed.",
            listOf(
                "Type [[ in a note: matching titles appear above the keyboard. Tap one to finish the link.",
                "A link to a note that doesn't exist yet makes it when you tap the link.",
                "Rename a note and every link to it is updated for you.",
                "Put ! before a link, ![[Note]], on its own line to show that note inside this one.",
            ),
            HelpTry.NEW_NOTE, "wiki link backlink embed rename [[",
        ),
        HelpGuide(
            "tags", WRITING, "Tags",
            "Tag notes to gather them across folders.",
            listOf(
                "Write #word anywhere in a note, or tap Tag in the row of chips under its title.",
                "In the notes list, More → Filter by tag… shows every tag with its count.",
                "In that list, the quill beside a tag renames it in every note.",
            ),
            null, "hashtag label filter rename tag",
        ),
        HelpGuide(
            "find-in-note", WRITING, "Find and replace in a note",
            "Find every match in the open note, and replace one or all.",
            listOf(
                "Open More options → Write → Find and replace, or press Ctrl F.",
                "Case and accents don't matter: \"cafe\" finds \"Café\". Previous and next go round the note.",
                "Type a replacement, then Replace for this match or Replace all.",
            ),
            null, "search replace match",
        ),
        HelpGuide(
            "focus", WRITING, "Focus, goals and full screen",
            "Quiet the page while you write.",
            listOf(
                "More options → Focus → Focus mode fades everything but the paragraph you're in.",
                "Typewriter scrolling, in the same section, keeps the line you're typing at the same height.",
                "Word goal… sets how many words to write; a ring under the title fills as you go, and a tap on it changes the goal.",
                "Full screen hides the bars; in Read, Drop cap in Read sets a large first letter.",
            ),
            null, "distraction free typewriter word count target",
        ),
        HelpGuide(
            "sessions", WRITING, "Writing sessions",
            "Write against a timer, a word target or both, Pomodoro-style.",
            listOf(
                "In a note, open More options → Focus → Writing session…, choose a timer (25 min, say), a word target, or both, then Start session.",
                "A chip under the title shows the time left, with Pause (or Resume) beside it; tap the time to see the words added and End session.",
                "It keeps time if you leave the app. When the time is up (or, with no timer, the words are written), a summary shows the words, time and pace.",
                "End session finishes early. Every session is kept: see More → Statistics on the notes list.",
            ),
            HelpTry.STATISTICS, "pomodoro timer sprint word target session focus pace",
        ),
        HelpGuide(
            "versions", WRITING, "Version history",
            "Earlier versions are kept as you write, one every ten minutes of writing.",
            listOf(
                "Open More options → History → Version history.",
                "Open a version to compare it with now: cut words and new words are marked.",
                "Put back one paragraph, or choose Restore the whole version. Undo puts it back again.",
            ),
            null, "history restore compare undo snapshot",
        ),
        HelpGuide(
            "comments", WRITING, "Comments and outline",
            "Leave notes in the margin, and move around long notes by their headings.",
            listOf(
                "Select words, then More options → Write → Comment on selection (Ctrl M).",
                "More options → Write → Comments lists them; resolve one when it's done.",
                "More options → Write → Outline (Ctrl O) lists the headings; tap one to go there.",
            ),
            null, "margin annotate headings navigate",
        ),
        HelpGuide(
            "note-extras", WRITING, "Cover, reminder, print",
            "A note's More options hold the rest of what a note can do, in sections: Write, Focus, Look, History and Note.",
            listOf(
                "More options → Look → Add cover picture puts a picture above the title.",
                "More options → Note → Remind me… sets a reminder, once or repeating; it shows in the note's header and on its card.",
                "More options → Share… → Print or save as PDF opens the print dialog: a printer, or Save as PDF.",
                "More options → Note → Save as template keeps the note as a starting point for new ones.",
            ),
            null, "cover picture reminder notification pdf print template",
        ),
        HelpGuide(
            "share-out", WRITING, "Share a note",
            "Send a note to another app as text, a Markdown file, a PDF or a picture.",
            listOf(
                "In a note, open More options → Share…, a button along the top.",
                "Pick Text, Markdown file, PDF or Picture; the phone's share sheet opens. Print or save as PDF prints instead.",
                "To send several notes, choose them in the list and use Export as Markdown… under More.",
            ),
            null, "send export pdf markdown image picture",
        ),
        HelpGuide(
            "looks", WRITING, "Icon, colour, status and appearance",
            "Make a note easy to spot, mark where it stands, and set how it reads.",
            listOf(
                "More options → Look → Icon and colour… marks the note's card with an icon and a colour.",
                "More options → Look → Status… labels it Idea, Draft, Revising, Done or your own word; Filter by status… in the list finds them.",
                "More options → Look → Appearance… sets this note's font, size, page width, line spacing and paper.",
            ),
            null, "status label draft icon colour color font size width line spacing paper texture",
        ),

        // ---------------------------------------------------------------- Organising
        HelpGuide(
            "folders", ORGANISING, "Folders",
            "Folders hold notes, and folders inside them.",
            listOf(
                "Tap New folder in the row of folders above your notes.",
                "Tap a folder to open it; the back arrow goes up one folder.",
                "Hold a folder for Rename, Move to folder…, Icon and colour… or Delete folder (its notes are kept, and Undo brings it back).",
                "A new note made inside a folder goes into it.",
            ),
            null, "subfolder nest directory",
        ),
        HelpGuide(
            "move-pin", ORGANISING, "Move, pin and duplicate",
            "Pin, move or copy a note from the list.",
            listOf(
                "Hold a note to choose it; the bar at the bottom then pins, moves, tags or trashes it, and More at the top duplicates it.",
                "Pinned notes wear a ribbon and stay at the top.",
                "Swipe a note right to pin it and left to move it to the trash, unless you've changed swipes in Settings → Help and customising → Customise.",
            ),
            HelpTry.CUSTOMISE, "pin swipe duplicate move folder",
        ),
        HelpGuide(
            "select-many", ORGANISING, "Choose several notes",
            "Act on many notes at once.",
            listOf(
                "Hold a note to choose it, then tap other notes to add them; Select all takes every note here.",
                "The bar at the bottom pins, moves, tags or trashes them all; More at the top duplicates, exports as Markdown, stars, archives or locks them.",
                "Every change offers Undo. Back, or the cross at the top, stops choosing.",
            ),
            null, "multi select bulk batch export zip",
        ),
        HelpGuide(
            "sort", ORGANISING, "Sort and view",
            "Choose how each folder is ordered and how its notes look.",
            listOf(
                "Tap Sort above the notes: Last edited, Date created, Title or Word count (and Manuscript order in a manuscript).",
                "Tap View: List, Compact (one line a note) or Cards (with each note's cover or first picture).",
                "Each folder remembers its own choice.",
            ),
            null, "order alphabetical date compact cards grid view",
        ),
        HelpGuide(
            "home", ORGANISING, "The home",
            "The top of your library: today's note, words and streak, tasks due, pinned and recent notes, and your places.",
            listOf(
                "Tap a section's name to fold or open it (Recently edited and Places start folded); hold it to move it up or down.",
                "Tick a task off where it stands; Undo brings it back. Tap Notes, under the home, to go to the list.",
                "Notes → More → Hide the home puts the list first; Show the home brings it back.",
            ),
            null, "dashboard today pinned recent",
        ),
        HelpGuide(
            "favourites-archive", ORGANISING, "Favourites and Archive",
            "Star the notes you return to; archive the ones you're done with without losing them.",
            listOf(
                "In a note, More options → Favourite (along the top), or choose notes and use More at the top.",
                "More options → Note → Archive takes a note out of the list and search (with Undo); is:archived finds it again.",
                "Both are places on the home, and in Notes → More → Places…; Unarchive brings a note back.",
            ),
            null, "star favorite archive hide done",
        ),
        HelpGuide(
            "smart-folders", ORGANISING, "Smart folders",
            "A saved search that stays up to date: by words, tags, status, date or favourites.",
            listOf(
                "On the home, under Places, tap New smart folder.",
                "Choose what it finds; it shows how many notes match as you go.",
                "Open it from the home like any place; edit or delete it from there.",
            ),
            null, "saved search filter rule",
        ),
        HelpGuide(
            "trash", ORGANISING, "Trash and Undo",
            "Nothing is deleted at once: trashed notes wait in the Trash.",
            listOf(
                "After moving a note to the trash, tap Undo in the message at the bottom.",
                "More → Trash lists trashed notes. Restore one, or delete it for good.",
                "Empty trash deletes them all for good; it asks first.",
            ),
            HelpTry.TRASH, "delete restore recover undo bin",
        ),

        // ---------------------------------------------------------------- Finding
        HelpGuide(
            "search", FINDING, "Search every note",
            "Search titles and text, and narrow it down with a few words.",
            listOf(
                "Tap the reading glass in the notes list (Ctrl F, or Ctrl Shift F in a note).",
                "#novel finds a tag; in:Letters a folder; title:chapter the title; -storm leaves a word out; \"night ferry\" finds the words together.",
                "has:task, is:pinned and after:2026-12-01 narrow by what notes hold, their state and when they were edited.",
                "no:tags finds notes without tags; no:links finds notes tied to no other note.",
                "Tap Search tips under the field for all of them, and Save search to keep one.",
            ),
            HelpTry.SEARCH, "find operators filter saved search",
        ),
        HelpGuide(
            "switcher", FINDING, "Go to a note",
            "Jump to any note, or run a command, by typing a few letters.",
            listOf(
                "In the notes list, More → Go to a note…, or press Ctrl P anywhere.",
                "Type part of a title and pick it; commands like New note and Today's note are listed too.",
                "Saved searches appear as commands.",
            ),
            HelpTry.QUICK_SWITCHER, "quick switcher command palette jump",
        ),
        HelpGuide(
            "backlinks", FINDING, "Linked from and mentions",
            "At the end of a note: the notes that link to it, and those that only name it.",
            listOf(
                "Linked from lists every note with a link to this one.",
                "Mentioned in lists notes that name this one without linking it.",
                "Tap Link beside a mention to turn it into a real link.",
            ),
            null, "backlinks unlinked mentions link it",
        ),
        HelpGuide(
            "web", FINDING, "The Web",
            "A chart of your linked notes: each note a star, each link a thread.",
            listOf(
                "Tap Web in the dock. Pinch to zoom, drag to look around.",
                "Tap a star to light its links; hold it for a preview; double-tap to open the note.",
                "Filter by folder or tag, or find a note and fly to it.",
                "In a note, More options → Note → Show in Web starts around that note.",
            ),
            HelpTry.WEB, "graph map constellation network",
        ),

        // ---------------------------------------------------------------- Tasks and days
        HelpGuide(
            "tasks", PLANNING, "Tasks",
            "Every checkbox in every note is a task, gathered on one page.",
            listOf(
                "Tap Tasks in the dock. Type in Add a task and choose Today, Tomorrow or No date.",
                "In any note, a line like - [ ] Send chapter three [due:: 2026-12-20] is a task with a date.",
                "Tap a task to set its time, repeat and reminders. Tick it to finish it.",
                "Switch between List and Calendar at the top.",
            ),
            HelpTry.TASKS, "todo checklist due date repeat",
        ),
        HelpGuide(
            "reminders", PLANNING, "Reminders",
            "A notification at the time you choose, with Done in it.",
            listOf(
                "On a task: tap it and choose At due time, 1 hour before or 1 day before.",
                "On any note: More options → Note → Remind me….",
                "Tap Done on the notification to tick the task without opening the app.",
                "When tasks are overdue, Tasks offers Move to today.",
            ),
            HelpTry.TASKS, "notification alarm overdue plan my day",
        ),
        HelpGuide(
            "daily", PLANNING, "Today's note",
            "One note for each day, kept in a Daily folder.",
            listOf(
                "In the notes list, More → Today's note, or press Ctrl D.",
                "The Daily folder shows a strip of days; tap one to open or start its note.",
            ),
            HelpTry.TODAY, "journal diary daily note date",
        ),
        HelpGuide(
            "templates", PLANNING, "Templates",
            "Start a note from a pattern: yours, or one of the starters.",
            listOf(
                "Hold New note and choose From template.",
                "Pick one of your templates or a starter; a starter's copy button makes an editable copy.",
                "Any note becomes a template with More options → Note → Save as template. Templates live in the Templates folder.",
            ),
            HelpTry.TEMPLATES, "pattern starter boilerplate",
        ),

        // ---------------------------------------------------------------- Capturing
        HelpGuide(
            "capture", CAPTURING, "Quick capture",
            "Catch a thought, photos, a voice note or a task in a moment.",
            listOf(
                "Hold New note and choose Quick capture (or use the Capture widget on your home screen).",
                "Choose New note or Task for today, then write. The first line is the title.",
                "Camera and Photos add pictures; Scan text and Scan code read them into the text.",
            ),
            HelpTry.CAPTURE, "widget photo scan ocr barcode camera",
        ),
        HelpGuide(
            "voice", CAPTURING, "Voice notes",
            "Record what you'd rather say than type.",
            listOf(
                "Hold New note and choose Voice note.",
                "The microphone is asked for the first time only. Tap Stop to finish; the recording stays in the note.",
            ),
            HelpTry.VOICE, "record audio microphone dictate",
        ),
        HelpGuide(
            "share-in", CAPTURING, "Share into Rhylotic",
            "Send text, links and pictures from other apps.",
            listOf(
                "In another app, choose Share and pick Rhylotic.",
                "Capture opens with what you shared; save it as a note.",
            ),
            null, "share sheet send link from browser",
        ),

        // ---------------------------------------------------------------- Collections and manuscripts
        HelpGuide(
            "collections", BOOKS, "Collections",
            "A folder of notes with fields, like books with Author and Status.",
            listOf(
                "Open a folder and tap Make a collection; pick a starter (Books, Recipes and more).",
                "Each item is a note with fields; New item is at the bottom.",
                "Switch views (Gallery, Board, Table, List, Calendar); sort and filter by the fields from the collection's menu.",
            ),
            null, "database fields properties board table gallery",
        ),
        HelpGuide(
            "manuscripts", BOOKS, "Manuscripts",
            "Write a book in chapters and scenes, then compile it.",
            listOf(
                "Open a folder and tap Make a manuscript. Folders inside it are chapters; their notes are scenes.",
                "New chapter and New scene are at the bottom; the Binder and the Corkboard show the shape of the book.",
                "Hold a chapter or scene and drag it to reorder.",
                "Compile makes a PDF, an EPUB e-book or a Word document.",
            ),
            null, "book novel chapter scene compile epub docx pdf",
        ),

        // ---------------------------------------------------------------- Keeping notes safe
        HelpGuide(
            "backups", SAFE, "Backups and restore",
            "Your notes live only on this phone. Back them up.",
            listOf(
                "Settings → Backups: choose a backup folder, then Back up now.",
                "Back up every day keeps the last 7 days in that folder; a password can protect them.",
                "Restore… opens a backup, shows what's in it and replaces your notes; Undo restore puts them back.",
            ),
            HelpTry.SETTINGS, "backup restore export save copy",
        ),
        HelpGuide(
            "locks", SAFE, "Locked notes",
            "Seal a note with a password, so it can't be read without it.",
            listOf(
                "In a note, More options → Note → Lock note…. The first time, choose a lock password and keep the recovery key.",
                "Locked notes don't show their text in the list, search or exports.",
                "Settings → Locks: fingerprint unlock, a new password, Lock now, and Lock Rhylotic to lock the whole app.",
            ),
            HelpTry.SETTINGS, "password pin encrypt private fingerprint",
        ),
        HelpGuide(
            "import", SAFE, "Bring notes in",
            "From Libraries 2, from Markdown folders and Obsidian vaults.",
            listOf(
                "Settings → Libraries 2 → Import notes… opens a backup or Markdown export.",
                "Settings → Markdown and Obsidian → Import a vault or folder… opens a zip.",
                "Importing again never makes copies of notes already brought in.",
            ),
            HelpTry.SETTINGS, "import obsidian markdown libraries 2 zip",
        ),
        HelpGuide(
            "attachments", SAFE, "Attachments and storage",
            "See every picture and file your notes hold.",
            listOf(
                "Settings → Storage → Attachments lists them with their size and the notes that use them.",
                "Rename one in place, or delete one (with Undo). Find unused attachments clears the ones no note uses.",
                "In a note, More options → Note → Attachments shows just that note's.",
            ),
            HelpTry.ATTACHMENTS, "files pictures storage space unused",
        ),
        HelpGuide(
            "statistics", SAFE, "Statistics",
            "How the writing is going.",
            listOf(
                "In the notes list, More → Statistics.",
                "Words this week and today, your current and longest streak, and words per day; tap a day to read it.",
                "Totals per folder (with its subfolders) and per manuscript, against its word target.",
            ),
            HelpTry.STATISTICS, "words streak count progress",
        ),
        HelpGuide(
            "activity", SAFE, "Activity",
            "What happened to your notes, and when.",
            listOf(
                "Settings → Activity lists notes made, edited, trashed and restored, imports and backups, by day.",
                "Tap an entry to open its note. The list stays on this phone, never in backups.",
            ),
            HelpTry.ACTIVITY, "history log events",
        ),
        HelpGuide(
            "problems", SAFE, "If something goes wrong",
            "Rhylotic keeps no analytics; problems stay on the phone until you share them.",
            listOf(
                "After a crash, the next launch offers Share the report; it never holds your notes' words.",
                "Settings → About → Send feedback makes a file with the app version, the phone and the recent log.",
                "Settings → Updates checks for a new version.",
            ),
            HelpTry.SETTINGS, "crash bug report feedback update version",
        ),

        // ---------------------------------------------------------------- Making it yours
        HelpGuide(
            "themes", YOURS, "Themes, accents and fonts",
            "Eight themes, each drawn on its own, and an accent colour for each.",
            listOf(
                "Settings → Appearance: Paper, Ink, Lamplight, Sepia, Slate, Forest, Midnight, High contrast, or Follow system.",
                "Accent offers a few colours chosen for the theme you're using; every one stays readable.",
                "Reading font sets the note text: Serif, Sans or Mono.",
                "App icon changes how Rhylotic looks on your home screen.",
            ),
            HelpTry.SETTINGS, "dark mode light colour color font icon appearance",
        ),
        HelpGuide(
            "customise", YOURS, "Customise",
            "Arrange the app's controls the way you work.",
            listOf(
                "Settings → Help and customising → Customise.",
                "Swipe on a note: choose what swiping right and left does: Pin, Move, Trash or Nothing.",
                "Dock: move the places along the bottom; New note stays in the middle.",
                "Editor toolbar: reorder the tools and hide the ones you don't use.",
            ),
            HelpTry.CUSTOMISE, "swipe dock toolbar order arrange",
        ),
        HelpGuide(
            "shortcuts", YOURS, "Keyboard shortcuts",
            "With a keyboard attached, most things have a shortcut.",
            listOf(
                "Ctrl / in the notes list shows them all.",
                "Ctrl N a new note, Ctrl P go to a note, Ctrl D today's note, Ctrl F search.",
                "In a note: Ctrl B bold, Ctrl I italic, Ctrl K link, Ctrl Z undo, Ctrl E Read, Ctrl O outline.",
            ),
            null, "keyboard hotkeys ctrl",
        ),
        HelpGuide(
            "tips", YOURS, "Tips the first time",
            "A short tip shows the first time you meet some features.",
            listOf(
                "Dismiss a tip and it won't show again.",
                "Show tips again, at the top of Help, brings them all back.",
            ),
            null, "hints onboarding",
        ),
    )

    /**
     * Guides matching every word of [query] in their title, summary, steps or keywords (case and
     * accents ignored), best first: title matches, then summary, then the rest. Blank: all of them.
     */
    fun search(query: String): List<HelpGuide> {
        val words = fold(query).split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return all
        return all.mapNotNull { g ->
            val title = fold(g.title); val summary = fold(g.summary)
            val rest = fold(g.steps.joinToString(" ") + " " + g.keywords + " " + g.area)
            if (!words.all { w -> w in title || w in summary || w in rest }) return@mapNotNull null
            val score = words.sumOf { w -> when { w in title -> 3; w in summary -> 2; else -> 1 }.toInt() }
            g to score
        }.sortedByDescending { it.second }.map { it.first }
    }

    fun byId(id: String): HelpGuide? = all.firstOrNull { it.id == id }

    private fun fold(s: String): String =
        java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}
