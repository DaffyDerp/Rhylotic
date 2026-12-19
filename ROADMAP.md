# Rhylotic roadmap

> Rule: nothing goes under "Done" until it is verified (git ls-remote, CI logs, test reports). Unverified items say so.

Native Kotlin/Compose rewrite of Libraries 2, with all AI removed.
Updated after every change. Priority order: broken build/crash → bugs/stubs →
missing features → UX states → visual polish → performance/accessibility → new ideas.

## Resume here (for the next session)
- **Next task:** roadmap item 10b, Collections (Libraries 2 `folder.collection` → fields + table/board/calendar/timeline/gallery views). Then a quality pass (Templates + Collections), then Tasks.
- **How work is checked:** `./gradlew testDebugUnitTest :core:model:test` (Robolectric unit, UI and touch-target tests); screenshots with `./gradlew :app:recordRoborazziDebug --tests '*ScreenshotTest*' --tests '*DialogScreenshot*'` → `app/build/outputs/roborazzi/<Phone|SmallPhone>/<light|dark|night>/*.png`. After a push, CI's `screenshots` artifact can be downloaded with `gh api repos/EmotionalLeaves/writing-/actions/artifacts/<id>/zip` and reviewed.
- **Conventions:** stateless `*Content` composables for every screen (screenshots render them with sample data in `app/src/test/.../SampleData.kt`); UI coroutine scopes use `Dispatchers.Main.immediate`; previews/screenshots use `LocalInspectionMode` for still frames and synchronous loads; each DB change gets a migration + `MigrationTestHelper` test; tests run against real in-memory Room.
- **Limits of the build session:** tag pushes and GitHub API writes are refused by the session proxy; tags are made by GitHub Actions instead (see .github/workflows/tag-legacy.yml). Release signing uses the repo secrets.

## Safety work
Items 1–6 from the 2026-12-18 review are done; see Done below.

## Done
- 2026-12-18 Step 1: the archived `EmotionalLeaves/Writing` repo held only novel work (never Libraries 2), so Rhylotic moved to this fresh repo, `EmotionalLeaves/writing-`. Libraries 2 source recovered from the last APK is on branch `legacy-libraries2` (commit ab18a55; AI binaries left out), tagged `legacy-libraries2-final` by the tag-legacy workflow (verified with `git ls-remote --tags`).
- 2026-12-18 Foundation: Gradle version catalog; modules `app`, `core:{model,designsystem,database,datastore,data}`, `feature:{notes,settings,update}`; manual DI container; MVVM.
- 2026-12-18 Design system: three hand-made palettes (Paper light default, Ink, Night garden), serif/sans/mono reading font, 4dp spacing scale, shared empty/loading/error states.
- 2026-12-18 Room schema v1: notes, FTS4 index, folders (nested), tags, wiki links, version history. DataStore settings.
- 2026-12-18 Notes list: folders and sub-folders, search (FTS prefix + phrases), sort, pin, duplicate, move, trash with undo, TalkBack custom actions.
- 2026-12-18 Editor: autosave (600 ms), undo/redo, raw/formatted views, Markdown renderer (headings, lists, checkboxes, quotes, code, tables, rules, links), tappable `[[wiki links]]` that create missing notes, backlinks, version history with restore, word count.
- 2026-12-18 In-app updates from GitHub Releases (download with progress, install permission flow).
- 2026-12-18 CI: test, build, sign from secrets, verify signature, attach APK to a release; version code = run number. Release APK ≈1.6 MB.
- 2026-12-18 Trash screen: restore, delete for good, empty trash (each permanent step confirms); reached from the list's sort menu.
- 2026-12-18 Libraries 2 backup format documented in `docs/libraries2-format.md`.
- 2026-12-18 v0.1.3 published by CI run #3 with Rhylotic-3.apk attached (verified via the Releases API), which confirms the signing secrets are in place.
- 2026-12-18 Data-loss fixes (each with tests; verified by local test reports, CI confirmation pending in the next run):
  - 2a Emptying an existing note trashes it with its last text; only a never-written note created this session is discarded (EditorDiscardTest).
  - 2b Final save runs on the app-wide scope; save on ON_STOP (EditorSaveTest).
  - 2c Explicit and inline tags stored separately; inline recomputed every save; DB v2 migration (TagsTest, MigrationTest).
  - 2d Rename rewrites [[Old]], [[Old|alias]], [[Old#h]], ![[Old]] in all linking notes in one transaction, after a confirmation with the count (RenameLinksTest, RenameTest, EditorRenameTest).
  - 2e Version snapshot + save in one transaction (SaveTransactionTest).
- 2026-12-18 CI run #4 (fixes 2b–2d) passed; run #5 failed on a real bug the new UI test caught (navigate() called from Room's thread after "New note"); fixed, and run #6 passed (verified via the Actions API).
- 2026-12-18 Screenshot tests (Roborazzi 1.39): 9 screens/states × Paper, Ink, Night garden × 411dp and 360dp = 54 PNGs, recorded in CI and uploaded as the `screenshots` artifact; reviewed locally after every UI change. Compose UI tests through the real app: create → type → back → note exists; empty an existing note → trashed with its text kept; first-run and no-results empty states appear instead of a spinner.
- 2026-12-18 Spec fixes: all clickables ≥48dp (TouchTargetTest); folder options on long-press; task toggling by source line, skipping code and front matter (TaskToggleTest); Literata, Work Sans and IBM Plex Mono bundled (Latin, Latin Extended, Vietnamese). Release APK ≈2.1 MB (local build).
- 2026-12-18 CI run #7 (items 5 and 6) passed and published v0.1.7 (Rhylotic-7.apk, 2.15 MB). Its `screenshots` artifact (54 PNGs) was downloaded and reviewed; it matches the local images.
- 2026-12-18 Backup format and restore engine: zip with rhylotic-backup.json plus readable Markdown; optional password (AES-256-GCM, PBKDF2-SHA256 600k); restore in one transaction that rebuilds tags/links/previews/search, all-or-nothing (BackupRoundTripTest, 7 tests; confirmed by CI run #8).
- 2026-12-18 Backup UI (feature:backup): Back up now (to the chosen folder, or a picked file), backup folder via the Storage Access Framework, optional password stored Keystore-encrypted, daily WorkManager backups keeping the newest 7 of Rhylotic's own files (others never touched), safety copy before any restore (BackupManagerTest, 5 tests, local).
- 2026-12-18 Restore flow: Settings → Restore… → pick a file → password if needed (a wrong one says so) → summary (date, app version, notes, trash, folders, versions, how many current notes are replaced) → confirm → safety copy + restore → Undo restore (RestoreControllerTest, 3 tests; dialog screenshots for every step in all themes/sizes, local).
- 2026-12-18 Attachments: DB v4 table + files in app storage, referenced from notes as `att:<id>`; images on their own line render (decoded at ≤1600 px off the main thread, no placeholder flash), other attachments open via FileProvider; attachments are in backups and restored with them (AttachmentBackupTest, Migration3to4Test, ImageBlockTest; editor-image screenshot).
- 2026-12-18 Libraries 2 importer: backup zip, sealed backup (password), Markdown export; notes, nested folders (notebooks → top-level folders when more than one), tags, wiki links, attachments, dates, favourites, trash; unknown front matter kept; locked notes/attachments reported, not imported; re-import never duplicates and never overwrites a Rhylotic edit (Libraries2ImportTest with a realistic FakeLibraries2 fixture, 6 tests). UI: first-run welcome (Import from Libraries 2 / Start with a blank page, skipped for existing installs) and Settings → Libraries 2; preview, password, report dialogs (screenshots in all themes/sizes; UI test for the welcome).
- 2026-12-18 Pending renames: DB v5 `pending_renames`; recorded as soon as a new title is saved (keeping the original old title), cleared by Update links / Keep old links / renaming back / no links left; checked once per process start with a launch dialog (PendingRenameTest, EditorPendingRenameTest, Migration4to5Test; pending-rename screenshot).
- 2026-12-18 CI runs #9–#12 passed (backup UI, restore flow, attachments, importer + first run), verified via the Actions API.
- 2026-12-18 Tags: tag sheet with counts (Tags chip and menu), filter across all folders (explicit or inline, any case) with a clear banner and back arrow, empty state; editor tag row — hand-made tags removable, #tags from the text shown as such, Add tag with suggestions (TagFilterTest, EditorTagsTest; notes-tag-filter, tag-sheet, editor screenshots).
- 2026-12-18 Editor toolbar above the keyboard (bold, italic, heading cycle, bullets, checkbox, link, #) built on pure MarkdownEditing functions; `[[` autocomplete of note titles (prefix first, then newest; wildcards literal) that completes the link (MarkdownEditingTest, TitleSuggestionTest, UI test typing `[[Gro` → `[[Groceries]]`; editor-raw and editor-link-autocomplete screenshots).
- 2026-12-18 CI run #13 passed; its screenshots were downloaded and reviewed (tags, welcome, import, pending rename).
- 2026-12-18 Embeds: `![[Note]]` / `![[Note#Heading]]` on its own line shows the note (or section) in a card; tap the name to open; missing notes offer creation; nesting stops at 2 levels (EmbedTest; editor-embed screenshot).
- 2026-12-18 Cover pictures (`cover: att:<id>` in front matter, shown 16:9 above the title; add/change/remove from the menu via the photo picker; imported Libraries 2 covers show) and outlines (tap a heading to fold its section, sub-headings included; 48dp, TalkBack labels); word count ignores front matter (CoverTest, WordCountTest, OutlineFoldTest; editor-cover screenshot).
- 2026-12-18 Legacy tag: .github/workflows/tag-legacy.yml created `legacy-libraries2-final` on ab18a55 (Actions run "Tag legacy Libraries 2 source" #1 succeeded; verified with `git ls-remote --tags`).
- 2026-12-18 Importer checked line by line against legacy app.js (HE, zZ, Bb, Bv, buildZip, ML, KO, ib/lJ): fixed locked-note titles (taken from the placeholder md, not the lock), trashed folders and deleted notebooks (not recreated; their notes arrive in the trash), version history imported (encrypted versions counted and skipped), templates imported into a Templates folder. Fixture rebuilt to the exact record shapes (Libraries2ImportTest, 6 tests).
- 2026-12-18 Search polish: results show an FTS snippet around the match with matched words highlighted (title too); search can be narrowed to the current folder tree or tag; the last 5 searches show under an empty field (SearchPolishTest, HighlightTest; search-results, search-recent, search-scoped screenshots). Selected chips share one moss/sage style (rhyFilterChipColors).
- 2026-12-18 Scale: DB v3 stores a 200-char preview; the list pages a projection (no bodies) with Paging 3; search ranked by BM25 from FTS4 matchinfo with titles weighted 4×, then recency. ScaleTest with 5,000 notes (local): first page ≈50 ms; a word in every note ranked in ≈100 ms; a rare word ≈3 ms. The FTS query uses CROSS JOIN, because a plain JOIN with a bound MATCH took 4.9 s.
- 2026-12-18 Web: a map of linked notes (feature:web). Each linked note is a dot sized by its links; pinch to zoom, drag to pan, tap to select (its links light up and a card offers Open note / Centre), double-tap to open. Opened from the list's top bar or a note's menu ("Show in Web"), which starts on "Around this note" (2 links out) with a "Whole Web" switch. The layout is a force simulation (grid-bucketed repulsion, springs, cooling) warmed up off screen, so it opens already calm and stops computing once settled; labels are placed best-connected first and skipped where they would overlap. Over 1,500 linked notes it keeps the most-linked and says so. "Find a note" opens the Web as a searchable list, which is also the TalkBack route. States: loading, failed, no links yet, note not in the Web (WebGraphTest, ForceLayoutTest incl. 5,000 nodes, WebUiTest, touch targets; web, web-around-note, web-empty, web-loading screenshots).

- 2026-12-18 Quality pass 1 (after Search polish + Web): TalkBackLabelTest walks every screenshotted screen and fails on any tappable thing with nothing to read; it found task checkboxes that said only "checkbox" (they now say the task, marks stripped) and the New note button (now labelled once whether expanded or shrunk). Web motion: centring glides (420 ms), the selection card slides in and out; small webs open fitted above the card. Performance: WebScaleTest builds the Web of 5,000 notes / 15,000 links in ≈90 ms (capped at 1,500 notes, hubs kept). Overview sheet of all 35 screens reviewed for consistency (empty/loading/error states share MessageState/LoadingState; selected chips share one style).
- 2026-12-18 Templates: the small button above New note opens "Start from a template": your templates (notes in the Templates folder, edit button) and the 36 Libraries 2 starters by category (copy button makes an editable copy), with search and "+ Template". Placeholders use Libraries 2's grammar exactly ({{date}}, {{date+1}}, {{date:MMM D}}, {{time}}, {{title}}, {{cursor}}, {{ask:Question}}); expected outputs were produced by running Libraries 2's own code (tools/l2_expand.js) so imported templates fill identically. Questions are asked in a dialog; the new note opens with the cursor at {{cursor}}; props become front matter; unanswered titles fall back to the template name. Notes can be saved as templates from the editor menu; editing a template shows a placeholder bar. Imported templates now keep new-title, description and props (front matter `new-title:`, `description:`, `prop-*:`). Callouts (`> [!tip] Title`) render as tinted cards and multi-line quotes join (TemplateEngineTest, TemplatesRepositoryTest, CalloutTest, Libraries2ImportTest, NoteSafetyUiTest end-to-end; template-picker ×3, template-questions, editor-template, editor-from-template screenshots). Starters are generated from the legacy bundle by tools/extract_templates.js.

## Next (in build order, after the safety work)
1. **Backup and export**: done (see Done), including attachments.
2. **Restore**: done (see Done).
3. **Libraries 2 importer**: done (see Done).
4. **Pending rename**: done (see Done).
5. **Tags**: done (see Done).
6. **Editor toolbar**: done (see Done).
7. **Embedding, covers, outlines**: done (see Done).
8. **Search polish**: done (see Done).
9. **Web**: done (see Done).
10. **Templates**: done (see Done). 10b. Collections (fields; table/board/calendar/timeline/gallery views).
11. Tasks, due dates, repeats, reminders (WorkManager), calendar, Plan my day, Go to today.
12. Capture: quick capture, home-screen widget, share sheet, voice recording, photos, ML Kit OCR, barcode scan.
13. Privacy: locked notes/folders (PIN/biometric), full encryption + recovery key, print to PDF, activity log.
14. Garden (engraved-herbal style, no parchment, window sky, cat, touch, seasons; always daytime look).
15. Polish: first-run, motion pass, phone-size consistency checks.

## Known issues / ideas
- Robolectric doesn't route touches into sheet/dialog windows, so UI tests use semantics actions there; and a live dialog with stacked text fields never settles under the paused clock when screenshotted, so the questions dialog is shot as its card (TemplateQuestionsCard) over a scrim.
