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

## Scores (pass 4, 2026-12-19)

| Screen | Before | Now | Verdict |
|---|---|---|---|
| Notes list | 4 | 9 | Paper cards with soft shadows, small-caps colophon, gilt ribbon for pins, wordmark title, ink-drop dock with a fade under it. Weakest point: five bare icons in the bar are one too many. |
| Notes, first run (empty) | 4 | 9 | Engraved open book, Literata line, italic sentence, one action. |
| Notes, loading | 3 | 9 | Breathing ink dots, nothing else. |
| Notes, selecting | 4 | 9 | The count is set in Literata in the accent; cards wash when chosen. (Pass 3.) Still plain: the four action icons. |
| Notes, backup nudge | 3 | 9 | A gilt notice slip with its own icon and one action. |
| Notes, tag filter | 4 | 9 | The tag becomes the title; the explanation is a quiet line. |
| Search (recent, results, scoped, none) | 4 | 9 | Recent searches are quiet italic rows with a clock glyph under a small-caps overline, not chips. (Pass 4.) |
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
| Collections, field/view/filter editors | 4 | 9 | Paper slips that reorder by dragging a six-dot grip (the slip lifts and follows); Move up/down stay as TalkBack actions. (Pass 4.) |
| Collections, starters | 4 | 9 | Each starter has its own small jacket, names in Literata, fields in italic. (Pass 3.) |
| Tasks | 4 | 9 | A ledger: small-caps headers with counts, due dates in small caps (danger when late), the note in italic, ink-tick checkboxes. |
| Tasks, calendar | 4 | 9 | Almanac grid as in Collections. |
| Tasks, empty / loading | 4 | 9 | Engraved ledger and quill. |
| Task sheet | 4 | 9 | Three short questions (When, Repeat, Priority), each on its own paper card; chips wrap instead of scrolling out of sight. (Pass 4.) |
| Capture (type, voice, task) | 4 | 9 | Writing on a ruled sheet with an accent margin rule; compact Save pill. (Pass 3.) |
| Trash | 4 | 9 | Each discarded page is a dimmed paper card; Restore in ink, Delete in red. (Pass 4.) |
| Activity | 4 | 9 | A diary ledger: the time in the margin, a thread of ink with a bead per event, the verb in small caps over the note. At large text the time joins the verb line. (Pass 4.) |
| Settings | 3 | 9 | Theme swatches that preview each atmosphere, font specimens, every section on paper with an overline, colophon with the wordmark. |
| Settings sections (backups, import, locks, storage, garden, updates, activity) | 3 | 9 | Secondary actions inside every card share one shape: hairline, inked icon, label, chevron. Warnings are notice slips. (Pass 4.) |
| App lock | 3 | 9 | Engraved padlock, Literata title, one field, full-width Unlock. |
| Welcome | 4 | 9.5 | A title page: inkwell engraving, wordmark, asterism, three promises with Rhylotic Line icons. |
| Template picker | 4 | 9 | Templates are index cards: a red head rule, faint ruling, the name in Literata and the use in italic. (Pass 4.) |
| Dialogs (restore, import, recovery, locks) | 4 | 9 | Every dialog's confirming action is an inked pill, red when it deletes; the rest stay as text. (Pass 4.) |
| Large text (all) | 5 | 9 | Display type caps at 1.3x; theme swatches go two by two; font specimens keep their size; ledgers move times inline. (Pass 4.) |
| Tablet two-pane | 4 | 9 | The open note is a raised sheet beside the list on the desk; drop caps only where they can wrap. (Pass 3.) |

## Next iteration

Every screen now scores 9 or above. Still worth doing, in order:

1. Notes, selecting: the four action icons could carry labels at large text.
2. Dialogs: the longest (Libraries 2 unlock) could become a sheet.
3. Garden settings: the season and cat toggles as illustrated choices.

Everything stays under review: a new state or a regression drops it back here.
