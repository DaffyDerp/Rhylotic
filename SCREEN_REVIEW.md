# Screen review

A harsh pass over every screen in every state, against DESIGN.md §9. Each screen is scored 1–10
on hierarchy, rhythm and spacing, alignment, contrast, materials, delight, consistency with the
rest of the app, and robustness (large text, tablet, empty and error states). A screen ships at
**9 or above**. Scores are honest: where a screen is below 9, the reason and the next step are
written down, and it stays on the list until it gets there.

Before/after sheets (pre-overhaul CI screenshots against today's, every theme, plus LargeText and
Tablet) are in `docs/design/before-after/`: `notes.jpg`, `editor.jpg`, `showpieces.jpg`,
`lists.jpg`, `settings.jpg`, `large-text.jpg`, `tablet.jpg`. Regenerate them with
`tools/review/before_after.py`.

## Scores (pass 2, 2026-12-19)

| Screen | Before | Now | Verdict |
|---|---|---|---|
| Notes list | 4 | 9 | Paper cards with soft shadows, small-caps colophon, gilt ribbon for pins, wordmark title, ink-drop dock with a fade under it. Weakest point: five bare icons in the bar are one too many. |
| Notes, first run (empty) | 4 | 9 | Engraved open book, Literata line, italic sentence, one action. |
| Notes, loading | 3 | 9 | Breathing ink dots, nothing else. |
| Notes, selecting | 4 | 8.5 | Cards wash with the accent when chosen. The selection bar is still a plain bar with four icons; it wants a count set in Literata and the actions as labelled pills at large widths. |
| Notes, backup nudge | 3 | 9 | A gilt notice slip with its own icon and one action. |
| Notes, tag filter | 4 | 9 | The tag becomes the title; the explanation is a quiet line. |
| Search (recent, results, scoped, none) | 4 | 8.5 | Recessed field, gilt highlights, scope chips. Recent searches as chips feel slightly busy; they should be a short list of quiet text rows. |
| Tag sheet | 4 | 8 | Grained sheet and gilt grabber, but the rows are a plain list with pencils. Next: counts in small caps, the rename action revealed on long-press. |
| Editor, formatted | 4 | 9.5 | A printed page: display title, small-caps colophon, drop cap, editorial heading scale, hung quote mark, book table with tabular figures, inked code well, asterism. |
| Editor, raw | 4 | 8.5 | Serif reading type, floating tool tray, focus mode and typewriter scrolling. Raw Markdown symbols are not yet set in a lighter tone, which a writing app of this class would do. |
| Editor, find | 4 | 8 | Gilt highlights; the find bar itself is still a utilitarian row. Next: a slip like the notices, with the count in figures. |
| Editor, locked | 3 | 9 | Engraved padlock and key, one field, a full-width Unlock, fingerprint below. |
| Editor, item properties (collections) | 4 | 7.5 | The properties panel is a Surface with label/value rows. Next: a book-style definition list (small-caps labels, values in Literata) on paper. |
| Editor, paste link | 3 | 9 | Notice slip. |
| Editor, loading / missing | 3 | 9 | Ink dots; engraved lantern for the missing note. |
| Web | 4 | 9.5 | A celestial chart: folder-coloured stars sized by links, curved threads, graticule, night sky and twinkle in the dark themes, labels with zoom, drift. |
| Web, around a note | 4 | 9.5 | Focus lights the threads in the accent and dims the rest; the selection is a raised paper card. |
| Web, empty / loading | 4 | 9 | Engraved constellation. |
| Garden | 6 | 9 | An engraved botanical plate: form-following hatching, cross-hatching, stipple, pooled watercolour; deckled plate in lamplight on dark themes; herbarium sheets for beds. |
| Garden, plant card | 5 | 9 | Raised card, the plant on rag paper, small-caps species line. |
| Collections, gallery | 3 | 9.5 | Typographic jackets: banded paperback, gilt on cloth, modernist, herbarium. Looks like a shelf. |
| Collections, table | 4 | 9 | Book-style: small-caps header over a single rule, frozen title column with a soft edge, a fade where more columns wait, wrapping pills. |
| Collections, list | 4 | 9 | Paper cards with jacket thumbnails (ornament only at that size). |
| Collections, board | 4 | 8.5 | Raised cards; the columns still read as tinted strips rather than paper trays. |
| Collections, calendar | 4 | 9 | Almanac: small-caps weekdays, Literata month with old-style figures, ringed today, gilt dots. |
| Collections, empty / no match / loading | 4 | 9 | Engravings and one action. |
| Collections, field/view/filter editors | 4 | 7.5 | Consistent controls, but long stacks of rows with arrow buttons. Next: RhyGroup cards, drag handles instead of up/down arrows. |
| Collections, starters | 4 | 8 | A plain list of names and field summaries. Next: each starter with its own small jacket. |
| Tasks | 4 | 9 | A ledger: small-caps headers with counts, due dates in small caps (danger when late), the note in italic, ink-tick checkboxes. |
| Tasks, calendar | 4 | 9 | Almanac grid as in Collections. |
| Tasks, empty / loading | 4 | 9 | Engraved ledger and quill. |
| Task sheet | 4 | 8 | Every option is a chip, so the sheet is a wall of pills. Next: group by question with RhySegmented for priority and repeat presets. |
| Capture (type, voice, task) | 4 | 8 | Compact Save pill, recessed field, paper buttons. The big recessed field is heavy; it should be a sheet of paper with a ruled first line. |
| Trash | 4 | 8.5 | Small-caps dates, accent actions, no hairlines. Rows could be paper cards like the notes list. |
| Activity | 4 | 8.5 | Small-caps days and times. A ledger rule down the time column would finish it. |
| Settings | 3 | 9 | Theme swatches that preview each atmosphere, font specimens, every section on paper with an overline, colophon with the wordmark. |
| Settings sections (backups, import, locks, storage, garden, updates, activity) | 3 | 8.5 | All on paper cards now; their inner rows still mix button styles. |
| App lock | 3 | 9 | Engraved padlock, Literata title, one field, full-width Unlock. |
| Welcome | 4 | 9.5 | A title page: inkwell engraving, wordmark, asterism, three promises with Rhylotic Line icons. |
| Template picker | 4 | 8 | Search and lists are consistent; starters want jacket-like tiles. |
| Dialogs (restore, import, recovery, locks) | 4 | 8.5 | Grained raised card, Literata titles, quiet actions. Long ones still read as forms. |
| Large text (all) | 5 | 8.5 | Nothing clips; bars grow; jackets keep their lettering. The wordmark and display sizes get very large at font scale 2. |
| Tablet two-pane | 4 | 8 | Works; the gutter between list and page is a plain edge. Next: the page as a raised sheet with the list on the canvas. |

## Next iteration (in order)

1. Editor item properties → definition list on paper.
2. Collection field/view/filter editors → grouped cards, drag handles.
3. Task sheet → grouped questions, segmented controls.
4. Capture → ruled sheet of paper.
5. Tablet → page as a raised sheet.
6. Tag sheet, selection bar, find bar, starters and template tiles, board columns, raw-mode syntax tone.

Everything at 9 or above stays under review: a new state or a regression drops it back here.
