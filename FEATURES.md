# Rhylotic: every control, and whether it works

The functional audit (make-it-real, section 2). Every button, menu row, gesture, setting and
shortcut in the app, grouped by screen, found by reading the code (every clickable, menu item,
icon button, switch, chip and key handler), each marked **Works**, **Partial**, **Broken** or
**Missing** with the evidence for it. Audited 2026-12-20 on branch `audit` (from `next`: v0.1.93
plus the windowed long-note editor, the writer's pass, manuscript gaps and the emulator flows).

## How to read the evidence

**"Works" here means verified through the app in Robolectric, not on a device.** The brief's bar
is a real Android system; no Maestro flow has run on an emulator yet (the build machine has no
KVM, and GitHub, where the emulator runs, has refused this account since 2026-12-20). Until the
flows pass, read every **Works** as "works in Robolectric; device check pending (flow NN)". The
Counts below say how many rows have a flow written for that device check. Evidence is, strongest
first:

| Mark | Meaning |
|---|---|
| **app:** `Class.test` | A Robolectric test that starts the real app (`MainActivity`, its real database and navigation) and drives the control the way a person does: taps, long presses, typing, the menu, Back. Phone size, Paper. |
| **screen:** `Class.test` | A Robolectric test of the screen's own composable with sample state (no `MainActivity`). The control's wiring to the database is then read in code. |
| **unit:** `Class` | A test of the logic behind the control (repository, model). |
| **flow NN** | The Maestro flow `.maestro/NN-*.yaml` covers it. Written, **never run yet**: it confirms on a device later. |
| **read only** | I read the code and found nothing wrong, but no test drives it. |

Through-app test classes (all in `app/src/test/kotlin/com/daffyderp/rhylotic/`): `NotesListThroughAppTest`
(**NL**), `EditorThroughAppTest` (**ED**), `TasksThroughAppTest` (**TA**), `SettingsThroughAppTest`
(**SE**), `PlacesThroughAppTest` (**PL**); the driver is `AppDriver.kt`. Older through-app tests:
`NoteSafetyUiTest`, `PlacesNavigationTest`, `WritersPassDraftTest`, `ReopenWhereLeftUiTest`.

**One limit of Robolectric, found in this audit:** a dialog window that holds a text field never
settles under Robolectric (a bare Material `BasicAlertDialog` with a bare `BasicTextField` reproduces
it, so it is the test environment, not Rhylotic), and nothing on screen can be read while one is open.
Every control that asks in such a dialog (New folder, Rename, Add a tag, Tag selected notes, Lock
note…, lock and backup passwords, collection field values) is therefore marked from reading the code
and its device flow. The same happens to a **new** collection item's editor (title focused, the
item's fields above it); an existing item opens fine through the app.

Status counts are at the end.

---

## First run

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Start with a blank page | Ends the welcome; never shown again | Works | app: `NoteSafetyUiTest.firstRunWelcomeThenNeverAgain`; flow 01 |
| Import from Libraries 2 | Opens the file picker, then the import dialogs | Works | screen: `WelcomeUiTest.bothChoicesAreReachableAtTheLargestText`; unit: `Libraries2ImportTest`; flow 02 |
| Existing library skips the welcome | Anyone with notes goes straight to Notes | Works | read only |

## The places dock (Notes, Tasks, Web, Settings) and New note

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Notes / Tasks / Web / Settings tabs | Switch places, each keeping its state; Back goes to Notes | Works | app: `PlacesNavigationTest.placesAreTabsWithTheDockOnEach` |
| Notes tab while on Notes | Clears a tag filter, then leaves a folder, then scrolls to the top | Works | read only |
| New note (tap) | Makes a note (in the open folder) and opens it, title focused | Works | app: `PlacesNavigationTest.placesStayPutAndNewNoteWorksEverywhere`, NL `foldersAndSubfolders` (filed in the folder) |
| New note chevron / hold (the fan) | Voice note, Photo, From template, Quick capture | Works | screen: `NotesBarsUiTest.holdOpensTheFanAndEachWayStartsItsOwnKindOfNote`; app: `PlacesNavigationTest.newNoteOffersTheSameFourWaysOnEveryPlace` |
| Fan: Voice note | Capture, straight into recording | Works | app: PL `captureToolsAskWhatTheyNeed` (asks for the microphone) |
| Fan: Photo | Capture, straight into the camera | Works | app: PL `captureToolsAskWhatTheyNeed` (camera intent) |
| Fan: From template | The template picker (on any place it goes to Notes first) | Works | app: PL `templates`, `NoteSafetyUiTest.newNoteFromATemplateAsksThenFillsTheNote` |
| Fan: Quick capture | The capture screen | Works | app: PL `captureANote` |
| Wide screens: list and note side by side, one dock under both | | Works | app: `PlacesNavigationTest.placesStayPutOnATablet`, `onATabletChoosingNotesLeavesOneBottomBar` |

## Notes list

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Search notes / Close search (top bar) | Opens the search field; closing clears it | Works | app: NL `searchingAndSavedSearches` |
| More → Go to a note… (Ctrl P) | The quick switcher | Works | app: PL `theQuickSwitcher`, `PlacesNavigationTest.aSavedSearchRunsFromTheQuickSwitcher` |
| More → Today's note (Ctrl D) | Opens (or makes) today's daily note | Works | app: PL `dailyNotes`, `PlacesNavigationTest.todaysNoteFromTheMenu` |
| More → Places… | A sheet: Favourites, Archive (with counts), each smart folder, New smart folder; reachable with the home hidden or its Places folded | Works | app: `LibraryThroughAppTest.thePlacesAreReachableWithTheHomeHidden`; flow 53 |
| The library's top with every note in a folder | "Notes not in a folder appear here. Your N notes are in the folders above." (never "No notes in this folder yet", which is only inside a folder); nothing with no notes at all | Works | app: `LibraryThroughAppTest.theTopSaysTheNotesAreInTheFoldersAbove` |
| More → Filter by tag… | The tag sheet; a tag filters every folder | Works | app: NL `tagsAndTheMoreMenu` |
| Tag sheet: Rename #tag (quill) | Renames a tag in every note (asks the name in a dialog) | Works | screen: `TagRenameUiTest.eachTagHasARenameButton`; unit: `TagRenameTest`; dialog: read only, flow 04 |
| More → Trash (with count) | The trash | Works | app: NL `tagsAndTheMoreMenu`, SE `theTrash` |
| Show all notes (back arrow while filtered), Clear (tag line) | Ends the tag filter | Works | app: NL `tagsAndTheMoreMenu` |
| Up one folder (back arrow in a folder) | Goes to the parent folder | Works | app: NL `foldersAndSubfolders` |
| Folder chip (tap) | Opens the folder; its subfolders show as chips | Works | app: NL `foldersAndSubfolders` |
| Folder chip (long press) → Rename | Renames (asks in a dialog) | Works | app: NL `foldersAndSubfolders` (offered); dialog: read only, flow 04 |
| Folder chip (long press) → Delete folder (keeps its notes), and Undo | Deletes the folder; its notes and subfolders move up; Undo brings it back (same id, collection or manuscript plan kept) with them inside | Works | app: NL `foldersAndSubfolders`, `UndoThroughAppTest.deletingAFolderCanBeUndone`; flow 32 |
| Folder chip (long press) → Move to folder…, and Undo | The folder picker (a Find a folder field narrows the list); moves the folder into another (or to the top level); never into itself or its own subfolder, nor a manuscript into a manuscript | Works | app: `UndoThroughAppTest.movingAFolderIntoAnotherAndBack`; flow 35 |
| New folder chip (also on the blank page) | Makes a folder in the open folder (asks the name) | Works | screen: `BlankLibraryFolderUiTest`; dialog: read only, flow 04 |
| Make a manuscript / Open as manuscript / Open the manuscript (folder chip) | Lays the folder out as a manuscript, or opens it | Works | app: NL `aFolderBecomesACollectionOrAManuscript`, PL `aManuscript`; app: `ManuscriptThroughAppTest.aChapterFolderOffersItsManuscriptNotANewOne` (screen with the real database) |
| Make a collection (folder chip) → starter sheet | Makes the folder a collection from a starter, opens it | Works | app: NL `aFolderBecomesACollectionOrAManuscript` |
| Open as books / recipes / … (folder chip) | Opens the collection | Works | app: PL `aCollection` |
| Sort (Last edited, Date created, Title, Word count; Manuscript order in a manuscript's folders) | Orders the list; remembered per folder, per tag and for All notes (the app's setting, which unarranged folders follow) | Works | app: NL `sortingTheList`, `SortAndViewThroughAppTest` (3 tests); flow 33 |
| View (List, Compact, Cards) | Full cards; one ruled line a note; a grid of cards with the cover (or first) picture, or the opening words; remembered per folder | Works | app: `SortAndViewThroughAppTest.sortAndViewAreRememberedPerFolder`, `cardsShowPictures`; flow 33 |
| Note card (tap) | Opens the note (from a search, with the word found) | Works | app: NL `searchingAndSavedSearches`, `NoteSafetyUiTest` |
| Note card (long press) | Starts choosing notes, this one chosen (the note's actions are the selection's: one note can be chosen alone). The long-press menu it replaced is gone | Works | app: `BulkActionsThroughAppTest.aLongPressChoosesAndEachActionHasUndo`; flows 04, 30 |
| Swipe right / left on a card | Pin or unpin / trash (Undo in the snackbar) | Works | screen: `NoteSwipeUiTest.swipeRightPinsAndSwipeLeftTrashes` |
| Selection: tap cards, Leave selection, Back | Chooses notes; "N selected" | Works | app: `BulkActionsThroughAppTest`; screen: `SelectionUiTest` |
| Selection bar: Select all | Chooses every note here (the folder's, the tag's or the search's, not only those drawn) | Works | app: `BulkActionsThroughAppTest.selectAllDuplicateAndTrash`; flow 30 |
| Selection dock: Pin / Unpin, and Undo | Pins every chosen note; Undo puts each back as it was | Works | app: `BulkActionsThroughAppTest.aLongPressChoosesAndEachActionHasUndo`; flow 30 |
| Selection dock: Move, and Undo | The folder picker: a Find a folder field narrows the folders as letters are typed ("dra" finds Projects / Drafts), New folder "…" for a name that isn't one; moves every chosen note; Undo puts each back in its own folder | Works | app: same, `LibraryThroughAppTest.theSelectionBarsReadTheChosenNotes` (the filter); flow 30 |
| Selection: folder chips, New folder, Make a manuscript / collection, Sort, View while choosing | Rest (faded, not tappable) until the choosing ends | Works | app: `LibraryThroughAppTest.theSelectionBarsReadTheChosenNotes` |
| Selection bar: More → Pin / Unpin, Add to / Remove from favourites (each with a line saying what it does), Archive / Unarchive | Read the chosen notes: Unpin when all are pinned, Remove from favourites when all are starred, Unarchive when all are archived; each with Undo | Works | app: `LibraryThroughAppTest.theSelectionBarsReadTheChosenNotes`, `DepthPlacesThroughAppTest.chosenNotesGoToFavouritesAndTheArchive` |
| Selection dock: Tag (a slip above the dock: the tag, the library's tags as chips), and Undo | Adds one tag to every chosen note; Undo takes it off the notes that got it | Works (**changed**: was a dialog, which couldn't be driven under Robolectric) | app: same; flow 30 |
| Selection dock: Trash, and Undo | Trashes every chosen note; Undo brings them back | Works | app: `BulkActionsThroughAppTest.selectAllDuplicateAndTrash` |
| Selection bar: More → Duplicate | Copies every chosen note | Works | app: same; flow 30 |
| Selection bar: More → Export as Markdown… | A zip of `.md` files in their folders, pictures in `attachments/` with links pointing there, through the share sheet; locked notes left out (said on the slip) | Works | app: `BulkActionsThroughAppTest.exportAsMarkdownZip`; flow 30 |
| Selection bar: More → Lock note… (Lock notes… for several), and Undo | Locks every chosen note (asks for the lock password only when needed, or to choose one); Undo takes the locks off (their versions and comments, removed by locking, don't come back). Not offered when every chosen note is locked already (`LibraryThroughAppTest.lockedNotesAreNotOfferedLock`) | Works | app: `BulkActionsThroughAppTest.lockSeveralWithUndo`; flow 30 |
| Backup reminder: its action, Dismiss | Goes to Settings; hides the reminder | Works | screen: `DockLooksTest.theBackupNudgeKeepsItsWordsTogether`; unit: `BackupNudgeRuleTest`; action read only |
| Blank page: N notes in the trash | Opens the trash | Works | read only |
| Couldn't load notes → Try again | Retries the list | Works | read only |
| Keyboard: Ctrl N, Ctrl F, Ctrl /, Ctrl P, Ctrl D | New note, search, shortcuts card, switcher, today | Works | screen: `ListShortcutsUiTest.keyboardShortcutsOnTheList` |

## Search (in the notes list)

| Control | What it does | Status | Evidence |
|---|---|---|---|
| The field (Search every note), Search key | Ranked full-text search; Search key remembers it | Works | app: NL `searchingAndSavedSearches` |
| Operators (`#tag in: title: -word "phrase" has: is: after: before: on:`) | Narrow the search; each shows as a chip | Works | app: NL `searchingAndSavedSearches`; unit: `SearchOperatorsTest`, `SearchOperatorsRepoTest` |
| Operator chip (tap) | Takes that operator out of the query | Works | screen: `SearchOperatorsUiTest.eachOperatorIsAChipThatTakesItselfOut` |
| Everywhere / In folder / Only #tag chips | Where to search | Works | screen: `SearchOperatorsUiTest`; unit: `TagFilterTest` |
| Save search / Saved (tap to unsave) | Keeps the query under SAVED | Works | app: NL `searchingAndSavedSearches` |
| SAVED row (tap), Remove saved search (×, with Undo) | Runs it; removes it; Undo saves it again | Works | app: NL `searchingAndSavedSearches`, `UndoThroughAppTest.clearingSearchesCanBeUndone` |
| RECENT rows (tap), Clear (with Undo) | Runs it again; clears the list; Undo brings it back in order | Works | app: NL `searchingAndSavedSearches`, `UndoThroughAppTest.clearingSearchesCanBeUndone` |
| Search tips / Hide search tips, each tip (tap) | Shows the operators; a tip runs its example | Works | app: NL `searchingAndSavedSearches` (opens); screen: `SearchOperatorsUiTest.savedSearchesAndTipsShowWhenSearchIsEmpty` |
| Saved search as a quick-switcher command | Runs it from anywhere | Works | app: `PlacesNavigationTest.aSavedSearchRunsFromTheQuickSwitcher` |

## Quick switcher (Ctrl P, or More → Go to a note…)

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Type a title, Enter | Opens the best match | Works | app: PL `theQuickSwitcher`; screen: `QuickSwitcherUiTest.goesToTheBestMatchOnEnter` |
| A title that doesn't exist, Enter | Makes the note | Works | app: PL `theQuickSwitcher` |
| `>` commands: New note, Search every note, Today's note, Quick capture, Tasks, Web, Settings, Trash, Favourites, Archive, each smart folder ("Smart folder: …"), New smart folder, each saved search | Runs the command | Works | app: PL `theQuickSwitcher` (Tasks), `PlacesNavigationTest` (saved search), `LibraryThroughAppTest.thePlacesAreReachableWithTheHomeHidden` (Archive, a smart folder); screen: `QuickSwitcherUiTest.commandsAfterAChevron` |
| Arrow keys, Esc, tap outside, Back | Move, close | Works | read only |

## Editor: top bar, Write and Read

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Back to notes (and Back), or leaving any other way | Leaves; after a rename every `[[link]]` to the note (aliases, headings, embeds) names the new title, in one transaction, with nothing to answer (**changed**: the "Update links?" dialog came only on Back; leaving by a link, Show in Web or the switcher left links stale until the next launch) | Works | app: `LinksAndSplitThroughAppTest.renamingANoteRewritesItsLinksOnBack`, `renamingThenLeavingAnotherWayAndMoving`; unit: `EditorPendingRenameTest`; flows 04, 34 |
| Links after a move | Links name notes, not folders: a moved note's links and backlinks keep working | Works | app: `LinksAndSplitThroughAppTest.renamingThenLeavingAnotherWayAndMoving` |
| Undo / Redo (bar) | Word-by-word history, kept across restarts | Works | app: ED `undoRedoAndTheTwoViews`; screen: `UndoToolbarUiTest`, `UndoAfterKillUiTest` |
| Write / Read switch | Live preview editor / formatted page, keeping the place | Works | app: ED `undoRedoAndTheTwoViews`; screen: `ReadKeepsPlaceUiTest` |
| Read: empty page "Nothing written yet. Tap here or Write to start." (tap) | Goes to Write | Works (**fixed**: said "Tap the pencil", and there is no pencil) | app: ED `undoRedoAndTheTwoViews` |
| Title (tap in Read, type in Write, Enter) | Edits the title; Enter goes on into the text | Works | screen: `NewNoteTitleUiTest`; app: `WritersPassDraftTest` |
| Header chips: the mark, status pill, gilt star, goal ring ("66/3,000"), session ("13 min" with Pause/Resume), reminder bell ("Tomorrow 9 AM"), the day's words, then the tags and Tag (**changed**: were stacked lines and a tag row) | One wrapping row (words to 1.5× at most); the mark opens Icon and colour, the pill Status, the goal Word goal, the session its slip (Pause, End session, Close), the bell Remind me | Works | **app:** `EditorHeaderThroughAppTest` (4 tests: every chip and its slip, one at a time with find; the pill's slip saves a status; a session ending while a comment is written waits for it; at 2.0× on 360 dp with a goal, a session and a reminder the words start in the top half); screen: `GoalSlipUiTest` |
| Slips under the bar: one at a time (**fixed**: goal, reminder, the depth slips, session, summary and comment could all be open at once) | Opening one, from a chip or More, puts the open one away; find and the long-sentence marks (bars over the text) put the slip away and a slip puts them away | Works | **app:** `EditorHeaderThroughAppTest.chipsShowTheNotesSettingsAndEachOpensItsSlipOneAtATime` |
| Write: front matter folds to "Properties · N", or to nothing when the header's chips show every property in it (the cursor in it opens it raw) (**fixed**: showed as editable prose) | Settings off the page; typing never lands in the block; saved intact | Works | **app:** `FrontMatterThroughAppTest` (2 tests); unit (view): `FrontMatterFoldTest` (7 tests, a long windowed note too) |
| Daily strip in a daily note: days, Previous/Next week, This week | Opens or makes that day's note | Works | app: PL `dailyNotes`; screen: `DailyStripUiTest` |
| Header chips: a tag chip (tap) (**changed**: tags were a row of their own, now at the end of the chip row) | Removes the tag | Works | app: ED `readLinksBacklinksMentionsAndTags` |
| Header chips: Tag (add) | Adds a tag (asks in a dialog, with suggestions) | Works | unit: `EditorTagsTest`; dialog: read only, flow 04 |
| Collection item fields (tap a field) | Edit its value (date picker, rating, choices, text) | Works | screen: `CollectionEditUiTest`; app: PL `aCollection` (an item opens with its fields); value dialogs: read only, flow 11 |
| Read: `[[links]]` and web links (tap) | Open the note (made if missing) or the page | Works | app: ED `readLinksBacklinksMentionsAndTags` |
| Read: checkboxes (tap) | Tick the task in the text | Works | unit: `TaskToggleTest`; read only |
| Read: LINKED FROM rows | Open the linking note | Works | app: ED `readLinksBacklinksMentionsAndTags` |
| Read: MENTIONED IN → Link, the note's name | Links the mention; opens that note | Works | app: ED `readLinksBacklinksMentionsAndTags`; screen: `MentionsUiTest` |
| Read: embedded note card (tap) | Opens the embedded note | Works | unit: `BlockEmbedTest`; read only |
| Write: links in the text (tap) | Open the note or page | Works | read only |
| Write: paste a bare address → Make it a link / Keep as plain address | Offers a Markdown link | Works | screen: `PasteLinkUiTest` |
| Write: picture line → Small / Medium / Large / Full | Sets the picture's width | Works | screen: `InlineImageUiTest.pictureOffTheCursorLineAndResizeOnIt` |
| Write: lists continue on Enter, smart quotes | | Works | unit: `TypingTest`, `LiveEditTextTest` |
| Write: text selection → Comment (system menu) | Comment on the selection | Works | screen: `CommentsUiTest.addingACommentFromTheSelectionLeavesTheTextAlone` |
| Locked note: gate → Unlock (password), Use fingerprint | Opens the note | Works | app: SE `locksAndALockedNote` (password); fingerprint read only |

## Editor: format toolbar (Write)

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Bold, Italic | Wrap the selection (again unwraps) | Works | app: ED `theFormatToolbar` |
| Heading | `#`, then `##`, `###`, then off | Works | app: ED `theFormatToolbar` |
| Bulleted list, Checkbox | Toggle the line(s) | Works | app: ED `theFormatToolbar` |
| Link to a note | `[[…]]` around the selection | Works | app: ED `theFormatToolbar` |
| Tag | Writes `#` | Works | app: ED `theFormatToolbar` |
| `[[` suggestions row (chips) | Completes the link | Works | app: `NoteSafetyUiTest.typingDoubleBracketSuggestsNotesAndCompletesTheLink` |
| Template bar (in a template): Date, Time, Title, Cursor, Question… | Inserts placeholders | Works | screen: `TablesAndColumnUiTest.theTemplatePlaceholdersFadeAtTheEdge`; unit: `TemplateEngineTest` |
| Format bar: 24 tools (H1–H3, bold, italic, underline, strike, highlight in five colours, code; quote, lists, checklist, indent/outdent; note and web links, divider, table, callout, code block, footnote, date, tag) | Each one Undo step | Works | **app:** `FormatBarThroughAppTest`; unit: `FormatBarEditingTest`, `HighlightContrastTest`; flow 40 |

## Editor: More options (the note actions sheet)

A sheet (`NoteActionsSheet.kt`): four buttons along the top, then the sections Write, Focus, Look,
History and Note, then Move to trash. What it offers is data (`NoteActions`), tested on its own in
`NoteActionsSheetUiTest.theOldConditionsHold` (locked, Read or Write, templates, a table at the
cursor, a running session) and at 2.0× text on 360 dp (`atTwiceTheTextEveryRowIsA48dpStopWhoseWordsFit`).
The order (writing tools before housekeeping) is `WritingMenuUiTest`. Insert table left the sheet
(the format bar's Table and Insert's Table have it); Print or save as PDF moved into Share….

| Row | What it does | Status | Evidence |
|---|---|---|---|
| Top: Pin / Unpin | | Works | app: ED `theMenusNoteRows` |
| Top: Favourite (a toggle) | Stars the note | Works | app: `DepthPlacesThroughAppTest` |
| Top: Share… → Text, Markdown file, PDF, Picture | The share sheet with the note as plain words, a `.md` file (attachment links named by file), A4 PDF pages (Android's PDF writer; pages as pictures where it is missing), or one picture of the note in the current theme; not offered for a closed locked note | Works | app: `NoteShareThroughAppTest` (2 tests: the chooser intent and each file read back); unit: `PlainTextTest`; flow 31 |
| Top: Share… → Print or save as PDF | The system print dialog | Works | screen: `WritingMenuUiTest.shareOffersPrintOrSaveAsPdf`; unit: `NotePrinterTest.printingLaysOutTheNoteOffline` |
| Top: Note info | See Depth below | Works | app: `NoteInfoThroughAppTest`; flow 43 |
| Write → Find and replace | Find slip with the replacement open (from Read, goes to Write) | Works | app: ED `theMenusWritingTools`; screen: `FindReplaceUiTest`, `WritingMenuUiTest` |
| Write → Outline (Write) | Sheet of headings: tap jumps, drag the grip moves a section | Works | app: ED `theMenusWritingTools` (jump); screen: `OutlineUiTest`, `OutlineFoldTest` |
| Write → Research / Hide research (manuscript scenes with research) | Research notes beside or over the writing | Works | screen: `ResearchPaneUiTest` (9 tests) |
| Write → Edit table (Write, cursor in a table) | The table editor | Works | screen: `TableEditorUiTest` |
| Write → Comment on selection (Write) | The comment slip for the selection or the word at the cursor | Works | app: ED `comments`, `noDeadRowsInTheMenu` |
| Write → Comments (N) | Sheet: go to the words, Edit, Resolve/Reopen, Delete | Works | app: ED `comments` (Resolve); screen: `CommentsUiTest`, `CommentResolveUiTest` |
| Write → Copy link to this paragraph (Write, titled note) | Marks the paragraph `^id`, copies `[[Title#^id]]` | Works | app: ED `theMenusNoteRows`, `noDeadRowsInTheMenu` |
| Focus → Writing session… / End writing session | See Writing depth below | Works | app: `WritingSessionThroughAppTest`; flow 62 |
| Focus → Word goal… | The goal slip: Set goal, Remove goal, Cancel | Works | app: ED `theMenusWritingTools`; screen: `GoalSlipUiTest` |
| Focus → Focus mode, Typewriter scrolling (Write; switches) | Turn each on or off, remembered | Works | app: ED `theMenusWritingTools`; screen: `TypewriterEndUiTest` |
| Focus → Full screen (Write) | Hides the bars; Back brings them back | Works | app: ED `theMenusWritingTools`; screen: `FullScreenUiTest` |
| Focus → Drop cap in Read (Read; a switch) | Turns the drop cap on or off | Works | app: ED `readLinksBacklinksMentionsAndTags` |
| Look → Icon and colour…, Status…, Appearance… | See Depth below | Works | app: `IconsAndColoursThroughAppTest`, `StatusAndSnapshotsThroughAppTest`, `NoteAppearanceThroughAppTest` |
| Look → Add / Change cover picture | The system photo picker | Works | app: ED `coverPictureAsksThePicker` (picker asked) |
| Look → Remove cover picture | | Works | read only |
| History → Version history | Sheet: versions, compare, put a paragraph back, Restore the whole version | Works | app: ED `theMenusWritingTools` (opens); screen: `VersionHistoryUiTest`, `VersionRestoreUndoUiTest`; flow 11 |
| History → Keep a snapshot… | See Depth below | Works | app: `StatusAndSnapshotsThroughAppTest`; flow 51 |
| Note → Remind me…, Writing tools, Attachments | See Depth below | Works | app: `NoteReminderThroughAppTest`, `WritingToolsThroughAppTest`, `AttachmentsThroughAppTest` |
| Note → Show in Web | The Web around this note | Works | app: ED `theMenusNoteRows` |
| Note → Open beside… | Picks a note (the switcher, the open note left out) to show beside this one: side by side at 600 dp and wider, stacked on an upright phone; Back closes one half, leaving the other open | Works | app: `LinksAndSplitThroughAppTest.openBesideStacksUprightAndSitsSideBySideTurned` (stacked, then side by side after turning); flow 34 |
| Note → Save as template | Copies the note into Templates and opens it | Works | app: ED `theMenusNoteRows` |
| Note → Lock note… / Remove lock | Locks with the lock password (asks in a dialog) / removes it | Works | app: SE `locksAndALockedNote` (Remove lock); unit: `EditorLockTest`; Lock dialog: read only, flow 08 |
| Note → Archive / Unarchive | See Depth below | Works | app: `DepthPlacesThroughAppTest`; flow 53 |
| Move to trash | Trashes the note and goes back; the list offers Undo | Works | app: ED `moveToTrashFromTheMenu`, `UndoThroughAppTest.movingANoteAndTrashingFromItsPage`; flow 32 |

## Editor: slips, sheets and keyboard

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Find slip: field, Previous/Next match, Close find, Back | | Works | app: ED `theMenusWritingTools`; screen: `FindInNoteUiTest` |
| Find slip: Replace and options (⋮), Replace, Replace all, Match case, Whole words, Regex | | Works | app: ED `theMenusWritingTools` (Replace all); screen: `FindReplaceUiTest`, `ReplaceAllCaretUiTest` |
| Comment slip: Save, Cancel | | Works | app: ED `comments` |
| Table editor: cells, Add row below, Move row up/down, Delete row, Add column right, Move column left/right, Delete column, Align left/Centre/Align right, Cancel, Done | | Works | screen: `TableEditorUiTest` (3 tests), `TablesAndColumnUiTest` |
| Version history: a version (compare), All versions, Put this paragraph back / Put it back / Take it out, Restore the whole version | | Works | screen: `VersionHistoryUiTest`, `VersionRestoreUndoUiTest` |
| Outline: a heading (jump), a heading's fold, the grip (drag), Move up/down (TalkBack) | | Works | screen: `OutlineUiTest`, `OutlineFoldTest` |
| Shortcuts: Ctrl B, I, K, Z, Shift Z, Y, F, Shift F, O, R, M, E, N, D, P, / | As the shortcuts card says | Works | screen: `EditorShortcutsUiTest.everyEditorChordDoesItsJob` |
| Keyboard shortcuts card (Ctrl /) | | Works | screen: `EditorShortcutsUiTest.shortcuts` |

## Tasks

| Control | What it does | Status | Evidence |
|---|---|---|---|
| List / Calendar chips | | Works | app: TA `theCalendar` |
| Add a task field, Add task (+), Done key | Adds to "My tasks" | Works | app: TA `addTickAndPlanMyDay` |
| Today / Tomorrow / No date chips (quick add) | Due date of the next added task | Works | app: TA `addTickAndPlanMyDay` |
| A task's checkbox | Ticks it (repeats make the next one) | Works | app: TA `addTickAndPlanMyDay`; unit: `TasksTest` |
| "N tasks are overdue" → Move to today (Plan my day) | Moves every overdue task to today | Works | app: TA `addTickAndPlanMyDay` |
| A task row (tap) | The task sheet | Works | app: TA `theTaskSheet` |
| Sheet: Task (words) | Saved with Done | Works (**fixed**: see below) | app: TA `theTaskSheet` |
| Sheet: Today / Tomorrow / Next week / Other date… / No date | Reschedules | Works (**fixed**: on a task written by hand in a note, the first chip closed the sheet and dropped the words typed) | app: TA `theTaskSheet` |
| Sheet: Add a time… / All day | Time picker / clears the time | Works | read only (time dialog) |
| Sheet: No reminder / At due time / 1 hour before / 1 day before | Reminders; asks for notification permission | Works | app: TA `theTaskSheet`; unit: `ReminderSchedulingTest` |
| Sheet: Repeat chips (Never, Day, Weekday, Week, Month), Or write it out | | Works | app: TA `theTaskSheet`; screen: `TasksUiTest.sheetRejectsRepeatsItCantReadAndSavesOnesItCan` |
| Sheet: Priority (None, Low, Medium, High) | | Works | app: TA `theTaskSheet` |
| Sheet: Open "note", Done | Opens the task's note; saves | Works | app: TA `theTaskSheet` |
| Calendar: Previous / Next month, Today, a day | A day's tasks under the grid | Works | app: TA `theCalendar` |
| Reminders on any note: More → Remind me… (day strip, time field, repeat), header chip, bell on the card, notification Done | Front matter `remind:`; repeating ones move on | Works | **app:** `NoteReminderThroughAppTest`, `NoteReminderOpensTheNoteTest`; flow 19 |

## Capture (Quick capture, the widget, share-in)

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Discard and close (×) | | Works | app: PL `captureToolsAskWhatTheyNeed` |
| New note / Task for today chips | What Save makes | Works | app: PL `captureANote`, `captureATaskForToday` |
| The text box ("First line is the title") | | Works | app: PL `captureANote` |
| Save / Add task | Makes the note (and opens it) / adds the task | Works | app: PL `captureANote`, `captureATaskForToday` |
| Camera, Photos | Camera / photo picker; pictures attach | Works | app: PL `captureToolsAskWhatTheyNeed` (each asks its picker); attaching read only; flow 07 |
| Voice, Stop recording | Records a voice note (asks for the microphone) | Works | app: PL `captureToolsAskWhatTheyNeed` (permission asked); recording read only, flow 07 |
| Scan text, Scan code, Try again with the same photo | Camera, then on-device text or code reading | Works | app: PL `captureToolsAskWhatTheyNeed` (camera asked); unit: `ScannerTest`; flow 07 |
| An attachment chip (×) | Removes it | Works | read only |
| Share text, a link, pictures, audio or a PDF into Rhylotic | Capture opens filled | Works | app: `NoteSafetyUiTest.sharedTextBecomesANote` (the shared content's path); intent parsing read only; flow 07 |

## Web

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Find a note in the Web (as a list), a row (Centre on…), its Preview action | Flies to the note | Works | app: PL `theWeb`; screen: `WebMotionTest`, `WebUiTest.findANoteSelectsItAndOpens` |
| Tap a star, drag, pinch | Select, pan, zoom | Works | screen: `WebMotionTest.pickingANoteFliesToItAndSelectsIt`; gestures read only, flow 12 |
| Long press a star | Preview without selecting | Works | screen: `WebMotionTest.longPressPreviewsWithoutSelectingAndReleaseDismisses` |
| Card: Open note / Link from…, Centre | | Works | app: PL `theWeb` (Open note) |
| Filter → sheet: folders, tags, Clear, Done; a filter chip (removes) | | Works | app: PL `theWeb`; screen: `WebUiTest.aTagFilterNarrowsTheChartAndItsChipTakesItAway` |
| Lonely notes chip | The ring of unlinked notes | Works | app: PL `theWeb`; screen: `WebMotionTest.theLonelyChipShowsTheRingAndALonelyNoteOffersALink` |
| Around this note / Whole Web, hops | (From a note's Show in Web) | Works | screen: `WebUiTest.aroundAndWholeWebSwitch`, `hopsSetHowFarAroundTheNoteReaches` |
| Back to notes (empty or failed Web) | | Works | screen: `WebUiTest.emptyWebTeachesLinking` |

## Collections

| Control | What it does | Status | Evidence |
|---|---|---|---|
| View chips (gallery, board, table, list, calendar) | Switch views | Works | app: PL `aCollection` |
| Sort (icon) → By title, by a field | | Works | app: PL `aCollection`; screen: `CollectionUiTest.sortingAskedFromTheMenuReachesTheView` |
| An item (tap) | Opens it with its fields | Works | app: PL `aCollection` |
| New book / recipe / … (bar) | Makes an item and opens it | Works | screen: `CollectionNewItemBarTest.newItemIsALabelledButtonInTheBar`; unit: `CollectionsRepositoryTest`; the new item's editor: read only (see the Robolectric note), flow 11 |
| Board: drag a card to a column, a card's ⋮ → Move to | | Works | screen: `CollectionUiTest.boardCardMovesToAnotherColumn`, `CollectionEditUiTest.dragACardOntoAnotherColumn` |
| Table: a row (opens), footer totals (tap) | | Works | screen: `CollectionUiTest.tableRowsOpenTheirNote`, `CollectionEditUiTest.tableFooterTotalsCanChangeKind` |
| Calendar: months, a day | | Works | screen: `CollectionUiTest.calendarShowsTheDaysItems` |
| Filter chips (× removes), Clear filters | | Works | screen: `CollectionEditUiTest.aFilterIsBuiltFromChipsAndNarrowsTheView` |
| Collection options → Filter…, Fields…, Views… (pages; Back) | | Works | app: PL `aCollection` (each opens and goes back) |
| Fields page: Add a field, a field (edit: name, currency, Hide on cards, choices, colours, Move up/down, Remove), drag to reorder | | Works | screen: `CollectionEditUiTest` (7 tests) |
| Views page: Add a view, rename, remove, drag | | Works | screen: `CollectionEditUiTest`; read only |
| Turn back into a folder → Turn back | The folder is plain again, and you are back in it | Works (**fixed**: stayed on a "Not a collection any more" page) | app: PL `aCollection` |

## Manuscripts

| Control | What it does | Status | Evidence |
|---|---|---|---|
| New chapter (bar) | Adds a chapter folder | Works | app: PL `aManuscript` |
| New scene (in every chapter, binder and corkboard) | Makes a scene there and opens it | Works | app: PL `aManuscript`, `ManuscriptThroughAppTest.aSceneInTheFirstChapterTheTargetAndTheCompileChoicesAreKept` |
| Binder / Corkboard | | Works | app: PL `aManuscript` |
| A chapter or scene (tap) | Opens it | Works | screen: `ManuscriptUiTest.binderShowsTheBookInOrder` |
| More → Author and target… / Set a word target: Author, Word target, Save, Cancel | | Works | app: `ManuscriptThroughAppTest` (real database); screen: `ManuscriptUiTest.authorAndTargetAreSetOnASlipFromTheMenu` |
| More → Rearrange chapters and scenes, Move up/down, drag the grip, Done | | Works | app: PL `aManuscript` (on/off); screen: `ManuscriptUiTest.movingAChapterAndASceneByTalkBack`; flow 10 |
| More → Add a research folder | | Works | app: PL `aManuscript` |
| More → Stop being a manuscript | A folder again; back to it | Works | app: PL `aManuscript` |
| Compile → sheet: PDF / EPUB / Word, Title page, Scene titles, scene break marks, locked-scene warning (Don't compile / Compile anyway), Compile | Saves the file (EPUB, Word) or prints (PDF); choices remembered | Works | app: PL `aManuscript` (EPUB asks where to save), `ManuscriptThroughAppTest`; unit: `ManuscriptExportTest`; flow 10 |
| Rename a chapter (its quill → slip: Chapter, Cancel, Rename) | A chapter folder takes the name; a one-note chapter the title, and links to it follow | Works | app: `ChapterRenameThroughAppTest`; flow 35 |

## Templates

| Control | What it does | Status | Evidence |
|---|---|---|---|
| The picker: Find a template, a template (tap) | Makes a note from it (asks its questions) | Works | app: `NoteSafetyUiTest.newNoteFromATemplateAsksThenFillsTheNote` |
| Copy (a starter) | Copies it into Templates to change | Works | app: PL `templates` |
| Edit template (yours) | Opens it | Works | app: PL `templates` |
| + Template | A new blank template | Works | app: PL `templates` |

## Trash

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Restore, then Open (snackbar) | | Works | app: SE `theTrash` |
| Delete → Delete for good, and Undo | Leaves the list at once; deleted when the Undo slip goes (or the screen does) | Works | app: SE `theTrash`; flow 32 |
| Trash options → Restore all | | Works | app: SE `theTrash` |
| Empty trash → Delete for good, and Undo | As above, for every note in the trash | Works | app: SE `theTrash`; flow 32 |

## Settings

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Theme: eight themes (Paper, Ink, Lamplight, Sepia, Slate, Forest, Midnight, High contrast) and Follow system | | Works | app: SE `themesAndFonts`, `ThemesThroughAppTest` |
| Reading font: Serif, Sans, Mono | | Works | app: SE `themesAndFonts` |
| Backups: Back up now (no folder: asks where to save) | | Works | app: SE `backupsAndImportAskTheRightPickers`; unit: `BackupManagerTest`, `BackupRoundTripTest`; flow 09 |
| Backups: Restore… → password, Replace and restore, Undo restore | | Works | app: SE (picker asked); unit: `RestoreControllerTest`; dialogs: screen `DialogScreenshotTest.restoreDialogs`, flow 09 |
| Backups: Backup folder Choose / Change | | Works | app: SE `backupsAndImportAskTheRightPickers` |
| Backups: Back up every day (switch; asks for a folder first) | | Works | app: SE `backupsAndImportAskTheRightPickers` |
| Backups: Password Set / Change / Remove | | Works | unit: `BackupManagerTest`; dialog: read only |
| Libraries 2: Import notes… → password, Import, Unlock with PIN | | Works | app: SE (picker asked); unit: `Libraries2ImportTest`, `Libraries2VaultTest`; flow 02 |
| Updates: Check for updates, Download and install | From GitHub Releases | Works | unit: `ReleaseParserTest`; network: read only |
| Locks: Choose a lock password, the recovery key (Copy, I've kept it, Done) | | Works | unit: `LockRepositoryTest`; dialogs: screen `DialogScreenshotTest.lockDialogs`, flow 08 |
| Locks: Lock Rhylotic (switch) | | Works | app: SE `locksAndALockedNote`, `theAppLockGate` |
| Locks: Unlock with fingerprint (switch) | | Works | read only |
| Locks: Lock now | | Works | app: SE `locksAndALockedNote` |
| Locks: New password, New recovery key / Make a recovery key, Forgot password? | | Works | unit: `LockRepositoryTest`; dialogs: read only |
| Storage: Find unused attachments, Delete them → Delete, and Undo | The deletion waits ten seconds with Undo in the card (Settings has no slip), or until Settings closes | Works | app: SE `storage` (the deletion); Undo: read only |
| Storage: with locked notes closed → Enter the lock password | | Works (**fixed**: told you to "enter the password" under Locks, where there is no such control) | app: SE `storage`; the password prompt is the Locks one (read only) |
| Activity: the link, a row (opens its note), Clear → Clear list, and Undo | Clearing waits for its Undo slip | Works | app: SE `activity` |
| About → Send feedback | Shares a report (app, phone, screen, recent log, last crash) | Works | screen: `SendFeedbackUiTest`; `CrashPrivacyTest`; flow 15 |
| Themes (Paper, Ink, Lamplight, Sepia, Slate, Forest, Midnight, High contrast), accent per theme, app icon | Live miniatures; the icon switches launcher aliases | Works | **app:** `ThemesThroughAppTest`; unit: `ThemesTest`, `PaletteContrastTest`; flow 20 |

## App lock

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Gate: Lock password, Unlock | Opens the app; a wrong one says so | Works | app: SE `theAppLockGate` |
| Gate: Use fingerprint | | Works | read only |
| Gate: Forgot it? Use the recovery key → key, new password, Set password | | Works | unit: `LockRepositoryTest`; dialog: read only |

## Widgets and notifications

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Notes widget: a note (opens it), the title (opens the app), the pencil (Quick capture) | Pinned then recent; hidden when the app is locked | Works | unit (with the app): `NotesWidgetTest.listsPinnedThenRecentAndHidesEverythingWhenLocked`; taps read only, flow 07 |
| Capture widget: Note, Voice, Photo | Capture, ready for each | Works | read only (the same routes as the fan, tested above); flow 07 |
| Task reminder notification (tap) | Opens Tasks | Works | unit (with the app): `ReminderSchedulingTest.firingShowsTheTaskAndOpensTasks` |
| Notification: Done | Ticks the task | Works | unit (with the app): `ReminderSchedulingTest.theReminderTicksItsTaskFromTheNotification` |

## Missing (named in the owner's brief, not in the app yet)

Listed so nothing above looks finished when it isn't; each is a later section of the brief, not a
dead control (none of these has a button today).

- Notes list: "notes without tags or links" as a smart folder rule.

Added on `next` after the audit, each with through-app tests (rows below): the attachments manager, statistics, Markdown/Obsidian import, reminders on any note, the crash catcher and Send feedback.

## Added after the audit

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Settings → Markdown and Obsidian → Import a vault or folder… | A .zip becomes a folder; links, tags, pictures kept; a report of Added / Updated / Skipped / Read with care | Works | **app:** `MarkdownImportThroughAppTest`; unit: `MarkdownVaultImportTest`; flow 16 |
| Settings → Storage → Attachments; a note's More → Attachments | Filters, Open, Rename, Delete with Undo, Used in | Works | **app:** `AttachmentsThroughAppTest`; flow 17 |
| Notes → More → Statistics | This week, today, streaks, 30 days, writing sessions, totals per folder and manuscript | Works | **app:** `StatisticsThroughAppTest`; flow 18 |
| Insert menu: + on the bar or `/` at a line's start (image, camera, file, audio, table, callout, divider, date, toggle, maths, link card, embed, template, sketch) | Filters as you type; one edit | Works | **app:** `InsertMenuThroughAppTest`; unit: `InsertPartsTest`, `SketchTest`; flow 41 |
| Sketch sheet: pen, pencil, highlighter, eraser, five inks, pressure, undo/redo; Edit sketch | Saved as a picture plus strokes | Works | **app:** `InsertMenuThroughAppTest`; unit: `SketchTest`; flow 41 (no stylus pressure in Maestro) |
| Selection menu: Format, Link to a note, Make it a task, Comment, Copy as Markdown, Search for it | Keeps the selection | Works | **app:** `SelectionMenuThroughAppTest`; flow 42 |
| More → Note info | Dates, folder, tags, length, reading time, links both ways, attachments, versions; Readability and most used words (the Writing tools sheet) | Works | **app:** `NoteInfoThroughAppTest`; flow 43 |
| Settings → Help and customising → Customise: swipes, dock order, format bar order and hidden tools | Each with a live preview and a reset | Works | **app:** `CustomiseThroughAppTest`, `FormatBarThroughAppTest`; flow 21 |
| Settings → Help: searchable guides with Try it; first-time hints; Show tips again | 47 guides written from the app | Works | **app:** `FeelThroughAppTest`; unit: `HelpGuidesTest` (every place a guide names exists); flow 22 |
| Empty states with a tip (blank page with Try a sample note, empty folder, search, Tasks, Trash, Activity, Attachments, Statistics, collection, manuscript, research, Web) | Teach the next step | Works | **app:** `FeelThroughAppTest` (blank page, folder, Trash); the rest screen-level: `MakeItYoursScreenshotTest`; flow 22 |
| Selection menu → Look up: the word's senses by part of speech (definition, example, synonyms, opposites), offline from WordNet 3.0; See also and Nearby words; a synonym tapped takes the word's place (its capital and punctuation kept) | One Undo step | Works | **app:** `LookUpThroughAppTest` (2 tests: look up, replace, Undo; a form finds its base, nothing found offers nearby words); unit: `DictionaryTest` (the shipped asset, its size, look-ups), `LookUpRangeTest`; flow 60 |
| More → Writing tools (and Note info → Readability and most used words): Flesch reading ease with its name and the Flesch–Kincaid grade, sentences, average sentence and word, longest sentence; long sentences over 20/25/30/40 words; most used words (common words left out) | Highlight long sentences marks them in the text (a slip steps through them, the marks move with edits); a word's row opens find on it | Works | **app:** `WritingToolsThroughAppTest` (2 tests); unit: `WritingAnalysisTest` (9 tests: prose only, offsets, lists, quotes, syllables, scores); flow 61 |
| More → Writing session… (timer and/or word target, chips or Other), the session chip (time left, Pause/Resume; its slip: words added, End session), the summary (words, time, pace; Another session, Done), End writing session; Statistics → Writing sessions | Kept on the phone as it changes: survives leaving the app and the process being killed; a timer run out while away ends with its summary | Works | **app:** `WritingSessionThroughAppTest` (3 tests: start, count, pause, end, Statistics; process death; timer run out while away), `WritingSessionKeystrokeTest` (no extra allocation per keystroke on an 8,000-word note); unit: `WritingSessionTest` (7 tests); flow 62 |
| Crash notice on the next launch | "Something went wrong last time", with Send report | Works | screen: `CrashNoticeUiTest`; unit: `CrashCatcherTest`; flow 14 |

## Depth (section 4b, branch `depth`)

Each row is driven through the real app (`MainActivity`, its real database) by the named test, and
has a device flow (numbered from 50, written and syntax-checked, never run: no emulator here).

| Control | What it does | Status | Evidence |
|---|---|---|---|
| Note More → Icon and colour… | A slip under the bar: 30 icons, 9 curated colours (each shaded per theme to 3:1), a preview; Done writes `icon:`/`color:` into the front matter (one Undo step) | Works | **app:** `IconsAndColoursThroughAppTest.aNoteGetsAnIconAndColourShownOnItsCard`; unit: `DepthRepositoryTest.looksAndStatusComeFromTheFrontMatterAndReachTheList`, `NoteTintContrastTest`; flow 50 |
| Note card: icon and colour mark, star, status pill | The mark before the title; a gilt star and the status in the colophon | Works | **app:** as above (`look:lightbulb:sage` on the card); screen: `DepthScreenshotTest` `depth-cards` |
| Folder chip (long press) → Icon and colour… | A sheet with the same chooser; the chip wears the folder's icon in its colour | Works | **app:** `IconsAndColoursThroughAppTest.aFolderGetsAnIconAndColourShownOnItsChip`; flow 50 |
| Note More → Status… | A slip: Idea, Draft, Revising, Done and labels already in use as chips (each with its colour's dot), a field for one's own, Clear status; kept as `status:` | Works | **app:** `StatusAndSnapshotsThroughAppTest.aStatusShowsOnTheCardAndFiltersTheList`; flow 51 |
| Notes More → Filter by status… | A sheet of the statuses in use with counts; picking one searches `status:` everywhere | Works | **app:** as above; unit: `DepthRepositoryTest.favouritesAndStatusAreSearchOperators`; flow 51 |
| Search `status:draft` | Notes with that status label | Works | unit: `DepthRepositoryTest`; app: as above |
| Manuscript index card: the scene's status | A status pill in its colour (was accent small caps) | Works | read only (the same `StatusPill` as cards) |
| Note More → Keep a snapshot… | A slip with a name field; keeps the note as it is now under that name, never pruned | Works | **app:** `StatusAndSnapshotsThroughAppTest.aNamedSnapshotIsKeptAndAVersionCanBeNamed`; unit: `DepthRepositoryTest.namedSnapshotsAreNeverPruned`; flow 51 |
| Version history: named versions; Keep a snapshot…; Name / Rename this version… (compare view) | Named ones lead with their name and say "kept for good"; naming an automatic version keeps it | Works | **app:** as above |
| Note More options → Look → Appearance… | A slip: font (as the app, Serif, Sans, Mono), size (85–140%, two 48 dp steps), page width (Narrow, Normal, Wide), line spacing (Tight, Normal, Airy), paper (None, Laid, Cotton: a faint texture behind the page in Write and Read, every theme keeping 4.5:1); shown on the note while chosen; Done keeps `font:`/`font-size:`/`width:`/`line-height:`/`paper:`, Cancel puts it back; applied in Write and Read | Works | **app:** `NoteAppearanceThroughAppTest` (2 tests); unit: `NoteAppearanceTest`, `NotePaperTest`; flow 52 |
| The home (the library's top, above the notes not in a folder) | TODAY (today's note: its first words or "Not started", opens or makes it; the writing as one line, "412 words today · 6-day streak · 2,318 this week", opening Statistics; tasks due today and overdue, each opening its note, All tasks), PINNED (from folders; an unfiled pinned note leads the list just below instead, never shown twice), RECENTLY EDITED (from every folder; a locked note shows only that it is locked), PLACES; Recently edited and Places start folded so the first note is on the first screen; each section folds (tap its head) and moves (hold its head: Move up / Move down), remembered; every empty section says how to fill it; a NOTES head after the home (leading Sort and View, which then show only their glyph and choice, never cut) brings the notes to the top | Works | **app:** `HomeThroughAppTest`, `LibraryThroughAppTest.theFirstNoteIsOnTheFirstScreenUnderTheHome`, `anUnfiledPinnedNoteIsShownOnce`; unit: `HomeWritingLineTest`; screen: `DepthScreenshotTest` `depth-home*`, `LibraryScreenshotTest` `library-home*`; flow 55 |
| Home → a task's tick | A real tick (a 48 dp checkbox target): ticks the task off through Tasks (a repeat moves on), Undo on the list puts the note back as it was | Works | **app:** `LibraryThroughAppTest.aHomeTaskTicksOffWithUndo`; flow 55 |
| Home and place cards (hold) | A menu, every row with its icon: Open, Pin / Unpin and Add to / Remove from favourites (each saying what it does), Move to folder… (the folder picker), Archive or Unarchive, Move to trash; each with Undo | Works | **app:** `LibraryThroughAppTest.aHomeCardsHoldOffersTheSameActionsAsTheList`, `DepthPlacesThroughAppTest` |
| Notes More → Hide the home / Show the home | The home goes from the library's top (and comes back), kept on the phone | Works | **app:** `HomeThroughAppTest` |
| Home → Places → Favourites | Starred notes, newest first; a card's hold: the card menu above | Works | **app:** `DepthPlacesThroughAppTest.archiveWithUndoTheArchivePlaceAndFavourites`; flow 53 |
| Card (list, home, places) → Add to / Remove from favourites; note More → Add to favourites | Stars the note (a gilt star on its card) | Works | **app:** as above |
| Card → Archive; note More → Archive | Out of lists, the home and search (unless `is:archived`); Undo in the snackbar (on the list, when archived from inside the note) | Works | **app:** as above; unit: `DepthRepositoryTest.archivedNotesLeaveListsAndSearchButStayFindable`; flow 53 |
| Home → Places → Archive; its cards → Unarchive; note More → Unarchive | The archived notes; Unarchive brings one back (with Undo) | Works | **app:** as above; flow 53 |
| Home → Places → New smart folder (the editor) | Name, words, tags, status, edited (any time, today, 7 or 30 days, between two days), only favourites, icon and colour; a live "Finds N notes now"; Save opens it | Works | **app:** `DepthPlacesThroughAppTest.aSmartFolderFromTheHomeFindsItsNotesAndCanBeEditedAndDeleted`; unit: `DepthRepositoryTest.smartFolderRulesWriteASearchAndReadBack`, `aSmartFolderFindsWhatItsRuleSays`; flow 54 |
| A smart folder's place → Edit smart folder… / Delete smart folder | Edits its rule; deletes it, with Undo on the home | Works | **app:** as above; flow 54 |

## Counts

| Status | Rows |
|---|---|
| Works | 248 rows today (198 at the audit, with 7 fixed in it; the rest moved from Missing or added since as features landed on `next`) |
| Partial | 0 (6 found, all fixed) |
| Broken | 0 |
| Missing | 1 feature from the brief, listed under "Missing" above (no control yet: nothing dead in the app) |
| On a device | 0 verified (no flow has run yet); 77 of the 248 Works rows name a flow written for the check |

How the 198 are evidenced: 140 driven through the real app (**app:**, often only in part, as the
row says), 46 at the screen or unit level only, 12 read only.

Nothing was removed from the UI: every control found either works or was fixed.
