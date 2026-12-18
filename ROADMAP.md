# Rhylotic roadmap

> Rule: nothing goes under "Done" until it is verified (git ls-remote, CI logs, test reports). Unverified items say so.

Native Kotlin/Compose rewrite of Libraries 2, with all AI removed.
Updated after every change. Priority order: broken build/crash → bugs/stubs →
missing features → UX states → visual polish → performance/accessibility → new ideas.

## Waiting on the owner
- [ ] Create tag `legacy-libraries2-final` on branch `legacy-libraries2` (see Done → Step 1).
- [ ] Add repo secrets `SIGNING_KEYSTORE_B64` and `SIGNING_PASSWORD` (values in the "Rhylotic signing key" file sent in chat). Without them CI builds and tests but publishes no release.

## Done
- 2026-12-18 Step 1: the archived `EmotionalLeaves/Writing` repo held only novel work (never Libraries 2), so Rhylotic moved to this fresh repo, `EmotionalLeaves/writing-`. Libraries 2 source recovered from the last APK is on branch `legacy-libraries2` (verified with `git ls-remote`, commit ab18a55; AI binaries left out). **No tag exists**: this session's git proxy refuses tag pushes and GitHub API writes, so the owner must create `legacy-libraries2-final` (Releases → Draft a new release → tag `legacy-libraries2-final`, target `legacy-libraries2`).
- 2026-12-18 Foundation: Gradle version catalog; modules `app`, `core:{model,designsystem,database,datastore,data}`, `feature:{notes,settings,update}`; manual DI container; MVVM.
- 2026-12-18 Design system: three hand-made palettes (Paper light default, Ink, Night garden), serif/sans/mono reading font, 4dp spacing scale, shared empty/loading/error states.
- 2026-12-18 Room schema v1: notes, FTS4 index, folders (nested), tags, wiki links, version history. DataStore settings.
- 2026-12-18 Notes list: folders and sub-folders, search (FTS prefix + phrases), sort, pin, duplicate, move, trash with undo, TalkBack custom actions.
- 2026-12-18 Editor: autosave (600 ms), undo/redo, raw/formatted views, Markdown renderer (headings, lists, checkboxes, quotes, code, tables, rules, links), tappable `[[wiki links]]` that create missing notes, backlinks, version history with restore, word count.
- 2026-12-18 In-app updates from GitHub Releases (download with progress, install permission flow).
- 2026-12-18 CI: test, build, sign from secrets, verify signature, attach APK to a release; version code = run number. Release APK ≈1.6 MB.
- 2026-12-18 Trash screen: restore, delete for good, empty trash (each permanent step confirms); reached from the list's sort menu.
- 2026-12-18 Libraries 2 backup format documented in `docs/libraries2-format.md`.

## Next (in build order)
1. **Tags**: tag browser, filter by tag, edit tags in the editor (front-matter-free chips).
2. **Editor toolbar**: bold/italic/heading/list/checkbox/link buttons above the keyboard; `[[` autocomplete of note titles.
3. **Embedding** `![[Note]]` in the formatted view; **cover pictures**; outlines (collapsible headings).
4. **Search polish**: highlight matches in previews, search within tags/folders, recent searches.
5. **Libraries 2 importer** (first-run option + Settings): backup zip, sealed backup (password), Markdown export zip; folders, tags, links, attachments, dates; skip and report locked notes; re-import doesn't duplicate (`sourceId`).
6. **Web** mind map of linked notes (pan, zoom, centre on note, physics).
7. Templates → Collections (fields; table/board/calendar/timeline/gallery views).
8. Tasks, due dates, repeats, reminders (WorkManager), calendar, Plan my day, Go to today.
9. Capture: quick capture, home-screen widget, share sheet, voice recording, photos, ML Kit OCR, barcode scan.
10. Privacy: locked notes/folders (PIN/biometric), full encryption + recovery key, automatic backups (+password), zip export, print to PDF, activity log.
11. Garden (engraved-herbal style, no parchment, window sky, cat, touch, seasons; always daytime look).
12. Polish: bundled fonts (Literata/Work Sans/IBM Plex Mono as TTF), first-run, motion pass, phone-size consistency checks.

## Known issues / ideas
- Task checkbox toggling counts checkboxes inside code blocks and front matter too; make it skip those.
- Folder chip menu icon is a small touch target inside the chip; move options to long-press with a 48dp target.
- Large notes: the formatted view parses on every recomposition key change; consider caching per body hash for very long notes.
