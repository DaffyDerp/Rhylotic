# End-to-end journeys

Rhylotic's human journeys, driven by [Maestro](https://maestro.dev) on a real Android emulator
(API 34, x86_64, Google APIs image, KVM) in GitHub Actions. Each journey starts from a fresh install
state, uses the app the way a person does (taps, typing, the system pickers, rotating, killing the
app) and is recorded on video.

> **Status, honestly:** every flow below was written and syntax-checked (`maestro check-syntax`,
> Maestro 2.14.0), and the runner, host hooks, summary and file checks were dry-run with stand-in
> `adb`/`maestro` commands. **None of the flows has run on an emulator yet.** GitHub started refusing
> every call from the build session ("account suspended") before the first run could be pushed, and
> the build machine has no KVM to run an emulator locally. Expect the first CI run to fail on some
> selectors (the places most likely to need a fix are listed per journey); fix the flow when the
> flow is wrong, and file the app bug when the app is.

## Running

- **On CI:** `.github/workflows/e2e.yml` runs on every push to `main` (so before every release) and
  by hand: `gh workflow run e2e.yml --ref <branch> -f only="03-long-note 04-organise"` (empty `only`
  runs every journey). A full run takes roughly 60–90 minutes; the job's limit is 120.
- **Artifacts:** `e2e-videos` (one `<flow>.mp4` per journey) and `e2e-report`: `junit-report.xml`
  (all flows), `junit/<flow>.xml`, `summary.md`, `results.tsv`, `logcat/<flow>.txt`,
  `maestro/<flow>/` (Maestro's own output and every `takeScreenshot`), `failures/<flow>.png`,
  `failures/<flow>-hierarchy.json` and `failures/<flow>-crash.txt` for a failed flow,
  `checks/<flow>.log` for the host-side checks, `host-hooks.log`.
- **Locally** (needs an emulator or phone on adb, Maestro, Python 3; for journey 10 also
  `EPUBCHECK_JAR`, `pip install python-docx pypdf`):

      E2E_BUILD=1 ./gradlew :app:assembleDebug
      tools/e2e/run-flows.sh app/build/outputs/apk/debug/app-debug.apk e2e-out [flow names…]

## How it fits together

| Piece | What it does |
|---|---|
| `E2E_BUILD=1` | The debug APK also carries x86_64 (as `BENCHMARK_BUILD` does), so it installs on the emulator. No test hooks are compiled in. |
| `tools/e2e/run-flows.sh` | Installs the APK fresh, roots adbd (so a flow can move the clock), then for each flow: force-stop, `pm clear`, font scale 1.0, portrait, logcat cleared, `screenrecord` in 170 s parts (joined with ffmpeg), `maestro test` with JUnit output, logcat saved; on failure a screenshot, the view hierarchy and any crash. Always exits 0 so the emulator shuts down; the workflow fails afterwards if any flow failed. |
| `tools/e2e/host_hooks.py` | A local server (127.0.0.1:8765, this run only) for the steps a flow can't take on the phone: set the system font size, send a share intent "from another app", the Capture widget's tap, push a file to Downloads, wipe the app's data, open/close the notification shade, move the clock forward, read the phone's time, press-and-hold without waiting, crash the app (`am crash`). Only those fixed actions exist. Flows call it with `runScript: scripts/host.js` (env `ACTION`, `ARG`). |
| `tools/e2e/checks/<flow>.sh` | Runs on the host after that flow passes: `08-lock.sh` greps everything the app stores for the locked note's words; `10-manuscript.sh` pulls the compiled files and opens them with epubcheck 5.1.0, python-docx and pypdf; `14-crash-report.sh` and `15-send-feedback.sh` read the crash report and the feedback file off the phone and check what's in them (and that no note text is). |
| `tools/e2e/fixtures/` | `libraries2-backup.zip` (made by `tools/e2e/make_l2_fixture.py`, imported whole by `Libraries2ImportTest.theEndToEndFixtureImports`) and `ocr-sample.png`. |
| `.maestro/common/` | Sub-flows: fresh start past the welcome, a new note, a note with a picked `[[` link, Write mode, the system open/save pickers, the theme tour, a visit to one theme (`theme-visit`, journey 20). |

Selectors: Compose test tags are resource ids in every build (`testTagsAsResourceId` in
MainActivity), so flows use them (`dock-primary`, `editor`, `view-switch`, `rhy-field-text` for a
dialog's text field…) or visible words and content descriptions. Maestro matches text as a regex
over the whole text; list rows merge their texts, so rows are matched as `Title.*`.

## Journeys

Status for all: **written, never run on CI** (see above).

| # | Flow | What it does | Can't be automated / weakest point |
|---|---|---|---|
| 1 | `01-first-launch` | Welcome, skip import, new note from the dock, title and text, back: the note is in the list; kill and reopen: still there, welcome not shown again. | — |
| 2 | `02-import-libraries2` | Pushes the fixture to Downloads, Welcome → Import from Libraries 2 → system file picker → preview → Import. Checks notebooks became folders (Personal, Work) with the tree inside (Garden/Beds, Projects), the note's text and `[[links]]`, tags (explicit and inline), the picture in Read, backlinks, the trashed note in the Trash. | DocumentsUI wording ("Show roots", "Downloads"). |
| 3 | `03-long-note` | Heading, bold, a list continued by Enter and ended by Enter on an empty item, a checkbox the same way, smart quotes/em dash/ellipsis as typed, a `[[` link from its suggestion, a table from the table editor; rotate to landscape and back; tick the checkbox in Read; kill and reopen; everything is there, then Undo and Redo work across the restart. | Assumes Maestro's `inputText` sends key events the editor's TextWatcher sees (it does on Android: one character at a time). |
| 4 | `04-organise` | Folder and subfolder, move a note into the subfolder and up again (long press chooses it, Move in the selection dock), pin (ribbon), tag from the tag row, rename a note and go back (the link in the other note follows, nothing asked), move to trash, restore from the Trash. | — |
| 5 | `05-find` | Search plain words, `tag:`, `has:link`, an exclusion (`door -winter`, nothing found); the quick switcher (More → Go to a note…); backlinks ("Linked from") and an unlinked mention with **Link**, which writes the `[[link]]` into the other note. | — |
| 6 | `06-tasks-reminders` | Quick add (due tomorrow); tasks written in a note (one long overdue, one due in 3 minutes by the phone's clock); "Move to today" on the overdue notice (Plan my day); on the 3-minute task: reminder "At due time" and repeat "Day" from its sheet; the calendar; leave the app, wait for the reminder in the notification shade and tap its **Done**; the task is ticked and tomorrow's copy is open. | Waits up to 5 minutes for WorkManager to fire. |
| 7 | `07-capture` | Share text, a link and a picture into Rhylotic (the same intents another app sends) and save each; the Capture widget's tap (quick capture as a task for today); a 3-second voice note from the dock. | **Photo with OCR is not automated:** the emulator's camera shows a synthetic scene with no text, and the text reader is a Google Play services module that a CI Google APIs image may never download, so there is nothing to read and no reader to read it. **Placing the widget** on the launcher isn't automated (launcher-specific drag); its tap is sent as the same intent. Voice may fail on CI if the emulator has no audio input (`-noaudio`): that would be the environment, not the app. |
| 8 | `08-lock` | Lock a note with a new password (recovery key confirmed), the list shows no text, search finds nothing, kill and reopen: the note asks for the password, then reads. Host check: no file the app stores contains the note's words in plain text. | The host check may well fail: SQLite keeps old row versions in free pages and the WAL unless `secure_delete` is on (it isn't), and the note was saved in plain text before it was locked. If it fails, that is a real at-rest leak to fix (secure_delete, or VACUUM/checkpoint after locking). |
| 9 | `09-backup-restore` | Notes, a folder, a link and a tag; Settings → Backup folder → the system folder picker (Documents, Use this folder, Allow) → Back up now; wipe the app's data; Welcome → Settings → Restore… → the system file picker → Replace and restore; everything is back. | DocumentsUI wording; no test hook was needed. |
| 10 | `10-manuscript` | A folder of chapter notes made a manuscript, a new chapter and a new scene, a word goal and focus mode while writing the scene, chapters reordered (Rearrange → "Move Arrival up"), compile to EPUB and Word (saved to Downloads through the save picker) and PDF (through the print dialog's Save as PDF). Host check: epubcheck must pass; python-docx, pypdf and the EPUB's XHTML must contain the scene text, in the board's order. | Reordering uses the rearrange mode's move buttons, not a finger drag on the grip (Maestro has no press-hold-drag). The print dialog's controls are matched loosely and are the likeliest to need a fix. |
| 11 | `11-daily-templates-collections-versions` | Today's note (More → Today's note: the date strip, the Daily folder); a note from the Gift ideas template; a folder made a Books collection, a new book with Author and Status set, views switched (By status, Table, All books); version history: write, move the clock 11 minutes, change the text, compare with the earlier version, restore it, Undo the restore. | — |
| 12 | `12-web` | Linked notes; the Web place; filter by `#garden` and remove it; Find a note (as a list) → fly to Tomatoes; long-press the centred star: its preview shows while held; Open note. | The long press is held by the host (`input swipe` at 50% across, 39% down, where the Web centres a note) so the flow can look while the finger is down; if the chart's layout changes, the coordinates do too. |
| 13 | `13-themes-fonts-large-text` | At 1.3× and 2.0× system font size: every theme (Paper, Ink, Lamplight, Sepia, Slate, Forest, Midnight, High contrast, Follow system) and every font (Serif, Sans, Mono) visit Notes, a note in Read and Write, Tasks, the Web and Settings, asserting the words are there and screenshotting each. | "Nothing unreadable" is judged from the screenshots (`maestro/13-…/`), not by the flow. |
| 14 | `14-crash-report` | A note is open when the app crashes (host: `am crash`, which throws on the app's main thread like a real bug); the next launch shows "Something went wrong last time"; Dismiss: gone, and gone after a restart. A second crash; Share the report: the system share sheet; not offered again after a restart. Host check: the kept report has the stack trace, the main thread, the app and phone and the recent log, and none of the note's words. | Android's own "keeps stopping" dialog is closed if it shows. The share sheet is matched loosely (the file name or "Share"): Android 10+ doesn't show a share sheet's title. |
| 15 | `15-send-feedback` | Settings → About → Send feedback: the share sheet opens. Host check: the file has the app, phone, screen, recent log (with `Nav: settings`) and the crash section, and none of the note's words. | The share sheet is matched loosely, as in 14. |
| 16 | `16-import-obsidian` | Pushes `obsidian-vault.zip` (made by `tools/e2e/make_obsidian_fixture.py`) to Downloads; Settings → Markdown and Obsidian → Import a vault or folder… → the system file picker → the preview (7 notes · 4 folders · 4 attachments) → Import → the report (Added 7, the malformed files listed under "Read with care"); the vault is a folder "Garden vault" with Beds inside and no `.obsidian` or attachments folder; North bed keeps its front matter, `![[Seed list#To sow]]`, `[[Spring plan\|the plan]]`, its tags and the map picture; importing the same zip again skips all 7. Also imported whole by `MarkdownVaultImportTest.theObsidianFixtureComesInWhole` and through the app by `MarkdownImportThroughAppTest`. | DocumentsUI wording; whether the report row reads as "Added 7" to Maestro (merged row). |
| 17 | `17-attachments` | The journey 16 vault is imported (pictures, a PDF, an unused `Binary.md`) and a photo is shared in as "Ferry times"; Settings → Storage → Attachments: "5 attachments … 1 unused", types and sizes; the Unused filter shows only Binary.md; rename ferry sign.png in place; "Used in" Welcome opens the note; delete Binary.md, Undo, delete again and wait for the snackbar to go: it is gone; North bed's More → Attachments lists just its map and receipt under "In “North bed”". Also driven through the app by `AttachmentsThroughAppTest`. | Opening a file hands it to another app (not checked: the emulator may have no PDF viewer). |
| 18 | `18-statistics` | A folder "Garden" with a note typed in it, and a folder made a manuscript with a 100-word target and a chapter note typed; Notes → More → Statistics: This week, "Today, 2x words", tap today's bar, Garden's total (1 note, 1x words), The Crossing against its target. Also driven through the app by `StatisticsThroughAppTest` (streaks, longest streak, a tapped day, totals with subfolders, the manuscript's share). | The words-per-day count is recorded when typing pauses (as the session line is); if Maestro types faster than that, the count may still be catching up when Statistics opens. |
| 19 | `19-note-reminder` | A note "Call the boatyard"; More → Remind me… → its day on the week strip and the time two minutes ahead by the phone's clock (host hook), Weekly → Set reminder; the header reads "Reminder, Today …, every week" and the card "Reminder: Today …"; Home; the notification arrives, Done; the card no longer says Today (moved on a week); then a one-off two minutes ahead, whose notification, tapped, opens the note. Also driven through the app by `NoteReminderThroughAppTest` and `NoteReminderOpensTheNoteTest`. | Waits up to 5 minutes for WorkManager to fire (as journey 6). The week strip's day is found by its `day-circle-<date>` tag. |
| 20 | `20-themes-accents-icons` | Settings → Appearance: each new theme (Sepia, Slate, Forest, High contrast, Midnight) chosen from its miniature, the notes list visited and screenshot in each; Midnight's accents (Lavender, Moon gold, Aurora, not Paper's Lapis), Moon gold chosen ("Now Moon gold"); back on Paper its own Oxblood stands; the app icon switched to Ink, the app left and launched again, then back to Paper. Also driven through the app by `ThemesThroughAppTest` (the window's text repainted in the theme's ink and accent; the launcher aliases' enabled states). | The launcher's own redraw of the icon isn't checked (launcher-specific); the aliases' states are, in the Robolectric test. |
| 21 | `21-customise` | Settings → Customise: swipe left set to Move and right to Nothing; Web moved left in the dock; Tag hidden and Bold moved up in the toolbar list; in Notes the dock reads Notes, Web \| New note \| Tasks, Settings; a right swipe does nothing; a left swipe opens the folder menu and the note goes into Garden (not the trash); the usual dock order restored. Also driven through the app by `CustomiseThroughAppTest`. | The note's own toolbar isn't checked: the editor (being changed on the tools branch) doesn't read `LocalToolbarLayout` yet. Maestro's `swipe` from a list row must be fast enough to commit (as a flick). The folder menu's Garden is matched as `index: 1` (the chip is 0). |
| 22 | `22-help-hints-empty-states` | The blank page's tip and Try a sample note (opens "Welcome to Rhylotic"); an empty folder's way in; the swipe hint, dismissed and not shown after a restart; Settings → Help: "swipe" finds Customise, its steps, Try it opens Customise; "zebra crossing" finds no guide; Show tips again brings the hint back; the empty Trash's tip. Also driven through the app by `FeelThroughAppTest`. | — |
| 30 | `30-bulk-actions` | Two notes and a folder; a long press chooses (no menu); Select all; Tag on the slip above the dock ("Tagged 2 notes #coast"), Undo; Pin, Undo; Move into Archive, Undo; Duplicate from the selection's More; Export as Markdown… (the share sheet with the zip); Lock… choosing a lock password, the recovery key acknowledged; Trash, Undo. Also driven through the app by `BulkActionsThroughAppTest` (4 tests, which also read the zip back). | The share sheet is matched loosely (as in 14). The Lock dialog's fields are found by their labels. |
| 31 | `31-share-note` | A note with bold and a list; More → Share… → Text, Markdown file, PDF, Picture, each reaching the system share sheet, Back each time. The files themselves are read back by `NoteShareThroughAppTest`. | Under Robolectric Android's PDF writer isn't there, so the test covers the fallback (pages as pictures); the vector PDF path is only checked by this flow. |
| 32 | `32-undo` | Delete a folder and Undo (its note inside again); trash a note from its page and Undo on the list; in the Trash, Delete for good and Empty trash, each Undone before it happens. Also `UndoThroughAppTest`, `SettingsThroughAppTest.theTrash`, `.activity`. | — |
| 33 | `33-sort-and-view` | In a folder: Title and Compact, then Word count and Cards; the app killed and opened again: the folder still shows Cards by Word count. Also `SortAndViewThroughAppTest` (3 tests: per-folder memory, card pictures, manuscript order). | — |
| 34 | `34-links-and-split` | A note linked from another is renamed and left by Back: no question, and the other note shows the new title; More → Open beside… → the switcher → the two notes stacked; turned to landscape, side by side; Back leaves one note. Also `LinksAndSplitThroughAppTest` (3 tests, the rotation included). | `eraseText` on the title assumes the title field takes it as typing. |
| 35 | `35-folders-and-chapters` | Move a folder into another, Undo, again; inside, Make a manuscript, New chapter, its quill → the rename slip → "Arrival". Also `UndoThroughAppTest.movingAFolderIntoAnotherAndBack`, `ChapterRenameThroughAppTest`. | — |
| 40 | `40-format-bar` | The format bar: Heading 2 on a line and Undo taking it back in one step, Underline and a green Highlight round what is typed next, the bar scrolled sideways to Numbered list and Divider (Undo again); in Read the words show underlined and washed, with no `<u>`/`<mark>` in sight. | Scrolling the bar uses `scrollUntilVisible` RIGHT on a tool's name. |
| 41 | `41-insert-menu` | "/" opens the Insert menu and "/tog" filters it; Back puts it away; a toggle section, maths and (from +) a sketch drawn with one swipe, Done, the picture line and its Edit sketch; a link card from an address; in Read the toggle folds and opens, the maths is set, the card shows. | The link card's title depends on the emulator's network: offline it is titled from the address, which the flow accepts. The swipe on the canvas is Maestro's, so pressure is not exercised (Robolectric tests cover stylus-free drawing; pressure needs a real stylus). |
| 42 | `42-selection-menu` | A long press selects a word: Format (its slip; Underline; Undo), Make it a task, Search for it (the notes list searching). | The floating toolbar hides items behind its own overflow on narrow screens; the flow opens it when an item isn't showing, and its look differs across Android versions. |
| 43 | `43-note-info` | More → Note info: Created, Edited, folder, tags, length and reading time, links out (tapping one opens its note). | — |

## Bugs found while writing the flows

Found by reading the code each journey drives; none confirmed on the emulator yet.

1. **Fixed:** a reminder notification couldn't tick its task (journey 6). It now has a **Done**
   action (`ReminderDoneReceiver`, feature/notes `reminders/ReminderScheduler.kt`): it ticks the task
   in its note (a repeating task gets its next copy) and clears the notification, with the app
   closed. Test: `ReminderWorkerTest.theReminderTicksItsTaskFromTheNotification` (fails without the action).
2. **For the lead:** on a blank library (no notes, no folders) the notes list shows the blank page
   only, with no "New folder": a folder can't be made before the first note.
3. **For the lead (likely):** a locked note's earlier plain text probably survives at rest (no
   `PRAGMA secure_delete`, WAL not checkpointed after locking). Journey 8's host check will say.
4. **Minor:** the Web's list sheet says each row's long press opens a preview, but rows only have a
   TalkBack "Preview" action; a long press does nothing.
5. **Minor:** "Plan my day" exists only as "Move to today" on the overdue notice; nothing in the
   app is called Plan my day.
