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

## Scores (pass 3, 2026-12-19)

| Screen | Before | Now | Verdict |
|---|---|---|---|
| Notes list | 4 | 9 | Paper cards with soft shadows, small-caps colophon, gilt ribbon for pins, wordmark title, ink-drop dock with a fade under it. Weakest point: five bare icons in the bar are one too many. |
| Notes, first run (empty) | 4 | 9 | Engraved open book, Literata line, italic sentence, one action. |
| Notes, loading | 3 | 9 | Breathing ink dots, nothing else. |
| Notes, selecting | 4 | 9 | The count is set in Literata in the accent; cards wash when chosen. (Pass 3.) Still plain: the four action icons. |
| Notes, backup nudge | 3 | 9 | A gilt notice slip with its own icon and one action. |
| Notes, tag filter | 4 | 9 | The tag becomes the title; the explanation is a quiet line. |
| Search (recent, results, scoped, none) | 4 | 8.5 | Recessed field, gilt highlights, scope chips. Recent searches as chips feel slightly busy; they should be a short list of quiet text rows. |
| Tag sheet | 4 | 9 | Luggage-label rows: tag icon, name, "14 notes" in small caps, a faint quill to rename. (Pass 3.) |
| Editor, formatted | 4 | 9.5 | A printed page: display title, small-caps colophon, drop cap, editorial heading scale, hung quote mark, book table with tabular figures, inked code well, asterism. |
| Editor, raw | 4 | 9 | Markdown punctuation now recedes to a faint tone so the words lead; tool tray, focus mode, typewriter scrolling. (Pass 3.) |
| Editor, find | 4 | 9 | A raised slip under the bar, accent glass, the count in small-caps figures, gilt highlights. (Pass 3.) |
| Editor, locked | 3 | 9 | Engraved padlock and key, one field, a full-width Unlock, fingerprint below. |
| Editor, item properties (collections) | 4 | 9 | A catalogue card: small-caps labels, values in Literata, wrapping pills, quiet "Empty". (Pass 3.) |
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
| Collections, board | 4 | 9 | Columns are shallow paper trays that brighten under a held card; counts in figures. (Pass 3.) |
| Collections, calendar | 4 | 9 | Almanac: small-caps weekdays, Literata month with old-style figures, ringed today, gilt dots. |
| Collections, empty / no match / loading | 4 | 9 | Engravings and one action. |
| Collections, field/view/filter editors | 4 | 8.5 | Rows are paper slips with overline sections. (Pass 3.) Still: up/down arrows instead of drag handles. |
| Collections, starters | 4 | 9 | Each starter has its own small jacket, names in Literata, fields in italic. (Pass 3.) |
| Tasks | 4 | 9 | A ledger: small-caps headers with counts, due dates in small caps (danger when late), the note in italic, ink-tick checkboxes. |
| Tasks, calendar | 4 | 9 | Almanac grid as in Collections. |
| Tasks, empty / loading | 4 | 9 | Engraved ledger and quill. |
| Task sheet | 4 | 8.5 | Priority is now one segmented track. (Pass 3.) Due, remind and repeat are still rows of chips. |
| Capture (type, voice, task) | 4 | 9 | Writing on a ruled sheet with an accent margin rule; compact Save pill. (Pass 3.) |
| Trash | 4 | 8.5 | Small-caps dates, accent actions, no hairlines. Rows could be paper cards like the notes list. |
| Activity | 4 | 8.5 | Small-caps days and times. A ledger rule down the time column would finish it. |
| Settings | 3 | 9 | Theme swatches that preview each atmosphere, font specimens, every section on paper with an overline, colophon with the wordmark. |
| Settings sections (backups, import, locks, storage, garden, updates, activity) | 3 | 8.5 | All on paper cards now; their inner rows still mix button styles. |
| App lock | 3 | 9 | Engraved padlock, Literata title, one field, full-width Unlock. |
| Welcome | 4 | 9.5 | A title page: inkwell engraving, wordmark, asterism, three promises with Rhylotic Line icons. |
| Template picker | 4 | 8 | Search and lists are consistent; starters want jacket-like tiles. |
| Dialogs (restore, import, recovery, locks) | 4 | 8.5 | Grained raised card, Literata titles, quiet actions. Long ones still read as forms. |
| Large text (all) | 5 | 8.5 | Nothing clips; bars grow; jackets keep their lettering. The wordmark and display sizes get very large at font scale 2. |
| Tablet two-pane | 4 | 9 | The open note is a raised sheet beside the list on the desk; drop caps only where they can wrap. (Pass 3.) |

## Next iteration (in order)

1. Collection editors: drag handles instead of up/down arrows.
2. Task sheet: due, remind and repeat as grouped questions with segmented presets.
3. Settings sections: one button style inside each card.
4. Dialogs: long ones as sheets with grouped fields.
5. Search: recent searches as quiet rows, not chips.
6. Template picker: index-card tiles.
7. Trash and Activity: paper cards and a ledger rule.
8. Large text: cap the wordmark and display sizes at font scale 2.

Everything at 9 or above stays under review: a new state or a regression drops it back here.
