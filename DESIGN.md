# Rhylotic design language

**A private library at golden hour.** Editorial, literary, tactile, quietly luxurious. A room
you'd want to sit in: warm paper, good type, brass and leather, light coming in low across a desk.
Nothing in Rhylotic should look like a component sample. Every surface, control and motion is
designed here and built in `core:designsystem`; screens only compose these parts.

The test for every screen: *would it sit comfortably beside Things 3, Bear, Craft or Linear,
and would someone screenshot it to show a friend?*

---

## 1. Principles

1. **Type first.** Hierarchy comes from typography and space, not boxes and lines. If a divider
   seems needed, the spacing is wrong.
2. **Materials, not flat colour.** Surfaces are paper, card stock and lamplit glass: grained,
   layered, softly shadowed (light) or edge-lit (dark).
3. **One accent, used sparingly.** Each theme has one rich accent for the one thing that matters
   on screen (the primary action, the selection, the current match). Everything else is ink.
4. **Quiet until touched.** Rest states are calm; interaction answers with springs, ink and haptics.
5. **Three atmospheres, one house.** Paper, Ink and Lamplight differ in mood, not in layout.
6. **Accessible by construction.** 48 dp targets, 4.5:1 for all text (7:1 for body), every control
   labelled, every layout surviving font scale 2.0, reduced motion honoured.

---

## 2. Typography

Families (bundled, OFL): **Literata** (serif: display, titles, reading), **Work Sans** (UI labels),
**IBM Plex Mono** (code). Reading text follows the user's font choice; display and titles are
always Literata.

### Optical sizing
Literata is used as a variable font with an optical-size axis: display sizes set `opsz` near the
point size (tighter, higher-contrast letterforms), text sizes use `opsz 12`. Where the variable
font isn't available, the static cuts are used with tighter tracking at display sizes.

### Scale (sp · line height · tracking)
| Role | Font | Size | Leading | Tracking | Use |
|---|---|---|---|---|---|
| Display | Literata Light, opsz 60 | 44 | 48 | −0.025em | Screen titles (large) |
| Title 1 | Literata Regular, opsz 36 | 30 | 36 | −0.018em | Note title, section openers |
| Title 2 | Literata Regular, opsz 24 | 23 | 30 | −0.012em | Card titles, sheet titles |
| Title 3 | Literata Medium, opsz 18 | 18 | 25 | −0.006em | List row titles |
| Reading | user font, opsz 12 | 17.5 | 28 (1.6) | 0 | Note body, long text |
| Body | user font | 15.5 | 24 | 0 | Descriptions |
| Caption | Literata Italic | 14 | 20 | 0 | Quiet asides, captions |
| Label | Work Sans Medium | 14 | 20 | +0.01em | Buttons, chips |
| Small caps meta | Literata, `smcp` + `c2sc`, Medium | 12.5 | 18 | +0.06em | Dates, counts, folder names |
| Overline | Work Sans SemiBold, caps | 11 | 16 | +0.12em | Section labels |
| Mono | Plex Mono | 14.5 | 22 | 0 | Code |

### Rules
- **Measure:** reading text never wider than 66 characters (≈ 620 dp at 17.5 sp); centred on wide screens.
- **Leading:** 1.55–1.6 for anything read in paragraphs.
- **Small caps for metadata:** "EDITED 2H AGO · 412 WORDS" is set in true small caps, not shouting caps.
- **Labels:** a section label over a group of rows ("Linked from", "Resolved · 2", "Saved") is an
  Overline in capitals (`RhySectionLabel`); a label naming what a card, slip or field is ("Comment",
  "Changed", a field's label, a callout's kind) is small-caps meta in `inkSoft`. Never tracked sans
  in sentence case.
- **Typography:** curly quotes and apostrophes, en dashes for ranges, em dashes for breaks, proper
  ellipses (`…`), non-breaking spaces before units. Rendered views apply smart punctuation.
- **Hanging punctuation:** opening quotes in block quotes and pull quotes hang into the margin.
- **Opening initial:** a note's first paragraph (three lines or more; after its heading and any epigraph) opens with a three-line drop
  cap in the reading family's display cut, in the accent: its top on line 1's capitals, its
  baseline on line 3's, the text a fifth of an em from its ink. The column beside it must hold a
  real line (18 average characters, no line under 60% full); where it can't (font scale 2.0 on
  most phones) the paragraph opens with a **raised initial** instead: the letter at 2.2× the body,
  in the accent and the cap face, standing on line 1's baseline and rising above it, with no
  wrapped column. An opening quote hangs left of the letter in the margin, top-aligned with the
  cap, never nearer the window's edge than 12 dp, with the letter's ink on the text edge; it may
  shrink to fit the hang room (the real margin beside the text − 12 dp) but not below 0.38 of the
  cap. The real margin is the gutter on a phone, and on a tablet the gutter plus the space beside
  the 620 dp reading column, so there the quote hangs at full size. When the room can't hold it
  at 0.38 (every phone: the 20 dp gutter leaves 8 dp) the quote is set **inline** instead: 0.42 of
  the cap, top-aligned with it, its ink on the text edge and the letter after it. A raised
  initial's quote follows the same rule at the initial's size. The space between a quote's ink and
  the letter's is measured to the letter's ink in the rows the quote occupies (a T's crossbar
  counts; an A's far-off foot doesn't, so the quote tucks over it): 0.12 em of the quote, never
  under 2 dp.
- **Epigraph:** a quote before a note's first paragraph is an epigraph: italic at 0.9 of the body,
  its large opening mark placed by its measured ink (top on line 1's cap top in every font, shrunk
  rather than come within 12 dp of the edge), and its attribution (a last line, or a short
  capitalised tail, opening with a dash) on its own line, ranged right, in small caps. The first
  paragraph after it still takes the drop cap, as a chapter's does.
- **Numbers:** old-style figures in reading text (`onum`), tabular lining figures in tables and
  counts (`tnum lnum`).
- No ALL CAPS sentences; no underlines except links (thin, offset, accent-tinted).

---

## 3. Colour and atmosphere

Every theme defines the same roles. Values are final unless a contrast check fails.

Ink and Lamplight are both dark, so they are told apart at a glance by temperature: Ink is
cold and crisp (blue-black, ice-white type, fountain-pen blue, no vignette); Lamplight is warm
and glowing (brown-black under an amber lamp, cream type, a deep vignette).

Five more themes (section 4b) each have their own character, and none reads as another
(`ThemesTest` keeps canvas, ink and accent together far apart for every pair):
- **Sepia** (light): an old photograph. Tea-stained tan paper #E4D3B0, brown ink #3A2716, burnt
  sienna #9A4518; a 12% vignette and stronger grain. Deeper, yellower and browner than Paper.
- **Slate** (light): cool grey stationery in daylight, Paper's cool sibling. Blue-grey #E6E9EC,
  graphite #1B2128, slate teal #2B5A6E; little grain, no vignette.
- **Forest** (dark): a wood at dusk. Moss-black #0D1410, pale sage type #E4EBDB, a lichen accent
  #C8D27A; 30% vignette; pictures at 0.9 brightness.
- **Midnight** (dark): a clear night, violet where Ink is blue. Indigo #17112A, moonlit lilac type
  #EEE6FA, lavender #C6A0F7; a faint cool light from above (10%), 25% vignette; pictures at 0.85.
- **High contrast** (light): white paper on a #F2F2F2 window, black type, near-black secondary text
  #2E2E2E, cobalt #0037B3, no grain. Text and the accent reach 7:1 (AAA), marks 4.5:1.

Every theme defines every role (the table's, and washes, gilt, danger, the shadow or luminous edge,
grain, vignette, glow, picture brightness). Code wells are `sunken`, highlights and matches
`giltWash`. Material's container roles that Paper once fixed by hand are palette fields now
(`container`, `containerHigh`, `outlineSoft`, `onForestWash`, `onGiltWash`, `onDangerWash`,
`scrimTone`), with Paper keeping its exact values and the others derived.

**Accents.** Each theme offers three or four curated accents, its own first (Settings → Appearance
→ Accent), each with its `onAccent`, wash and deep: Paper Oxblood, Lapis, Verdigris, Plum; Ink
Fountain blue, Lilac, Honey; Lamplight Amber, Rosewood, Lamp teal; Sepia Sienna, Bottle green,
Faded indigo; Slate Slate teal, Cobalt, Aubergine; Forest Lichen, Copper, Bluebell; Midnight
Lavender, Moon gold, Aurora; High contrast Cobalt, Magenta, Rust. The choice is kept per theme
(Follow system uses the accent chosen for whichever of Paper and Ink it shows). Every accent is held
to the same rules as the theme's own (`PaletteContrastTest` and `SettingsColoursTest` run over
`AllPaletteVariants`): 4.5:1 on page and raised, 3:1 on sunken, `onAccent` and `accentDeep` 4.5:1,
ink 4.5:1 on its wash, and far from ink (so a switch that is on never looks like the accent).

| Role | Paper | Ink | Lamplight |
|---|---|---|---|
| `canvas` (window) | #F3ECDF warm ivory | #0A0E16 blue-black | #140E08 brown-black |
| `page` (sheet of paper) | #FAF5EA | #101622 | #1B140C |
| `raised` (card) | #FFFCF5 | #161E2D | #241A10 |
| `sunken` (wells, fields) | #EAE1D1 | #060910 | #0C0804 |
| `ink` (primary text) | #1D1A15 | #E6ECF4 ice white | #F1E4C9 cream |
| `inkSoft` (secondary) | #5E554A | #9AA7BA | #BCA682 |
| `inkFaint` (marks, rules; never text) | #887E71 | #5E6A7E | #7A6749 |
| `accent` | #7B2C30 oxblood | #86AEF0 fountain-pen blue | #F0A445 lamp amber |
| `onAccent` | #FCF3EC | #07122A | #221303 |
| `accentWash` (selection, highlight) | #F0DCD6 | #1C2B47 | #3E2A12 |
| `forest` (growth, done) | #2F5040 | #7FC4B8 | #B4BE7E |
| `gilt` (rare ornament) | #A27A32 | #B8C6DA steel | #E0B862 |
| `danger` | #9C3225 | #F2A2A0 | #F09A82 |

### Contrast
Checked by `PaletteContrastTest` (WCAG 2 ratios, computed in `Contrast.kt`) on page, raised and sunken
in every theme.
- **Text that carries information** (body, meta, dates, captions, previews, totals, weekday letters,
  checked-off tasks) reaches **4.5:1** against its surface: `ink` or `inkSoft`, never `inkFaint`.
  `inkSoft` measures 5.6–7.1:1 on Paper, 6.9–8.2:1 on Ink, 7.3–8.5:1 on Lamplight.
- **Placeholders are text** (WCAG 1.4.3): a placeholder is often a field's only label ("Add a task",
  "Title", "Find in note"), so it is `inkSoft` in italics (to tell it from typed text), 4.5:1 on the
  well. Only the placeholder of a field that also has a visible label may stay `inkFaint`.
- **3:1** is enough only for large text (18sp, or 14sp bold) and marks that are not text.
- **`inkFaint` is for marks:** rules, hairlines, grips, chevrons, Markdown's syntax ghosts (block markers, fences, table pipes; an inline element's revealed marks are drawn small, so in `inkSoft`), ornaments
  (the `⁂`), and placeholders of labelled fields. It measures at least 3:1 on every surface (Paper 3.07–3.89,
  Ink 3.05–3.31, Lamplight 3.14–3.67). The focus-mode fade is a deliberate exception. Lines that use it
  near text say why with a `// faint-ok:` note; `InkFaintUsageTest` fails on any other use as a text colour,
  and on a `faint-ok: placeholder` whose field has no visible label.
- `accent` on page and `onAccent` on accent reach 4.5:1 (accent is used for text); so do `accentDeep`
  on `accentWash` (selected chips) and the danger pill's text (`onDanger`: white on Paper, the dark
  ground on Ink and Lamplight).
- Labels in the Web reach 4.5:1; dimmed (unfocused) labels may drop to 3:1, never lower.

### One accent
The accent marks **the one primary action** on a screen (the dock's primary button, a dialog's confirm
pill, Save, Add) **or the current selection** (a selected chip's wash, today in a calendar, the
selected theme). Everything else speaks in ink:
- Secondary actions (Restore, Empty trash, Clear, Move to today, Scan text, Change, a dialog's Cancel)
  are `ink`; destructive ones are `danger`. Status lines ("Saved …") are `inkSoft`; a Settings card's
  action icons are `ink`. Switches that are on are `ink`, not the accent (nor near it: gilt sat too close to Lamplight's amber). `RhyTextButton` is accent by default, so secondary uses pass
  `contentColor = ink`; in a dialog's dismiss slot it is ink by itself.
- Metadata is `inkSoft`: dates are `inkSoft` small caps (`Rhy.type.meta`), `danger` only when overdue.
  Priority flags: high `danger`, medium `inkSoft`, low `inkFaint`. Activity icons and calendar dots
  are `inkSoft`.
- Chips: selected keeps the accent wash with `accentDeep` text and a dot; unselected is `ink` on sunken.
- Warnings use their own tone, not the accent: the overdue notice is a danger slip with an ink action.
- Progress bars are `forest` (growth), not accent.

This matters most in Lamplight, where the amber accent would otherwise light every date and button,
but it sharpens Paper and Ink too: the one accented thing is the thing to do.

### Surfaces and depth
- **Paper:** canvas → page → raised, each lighter. Raised cards carry a **soft layered shadow**:
  an ambient shadow (0 dp, 1 dp blur, 5% ink) and a key shadow (0, 6 dp, 18 dp blur, 7% warm
  brown #3A2A1A). No outlines.
- **Ink and Lamplight:** surfaces step *up* in lightness and carry a **luminous edge**: a 1 dp
  top highlight (white 7%) and a 1 dp outline of the accent at 6%, never a grey border.
- **Lamplight only:** a soft pool of amber light falling from the top of the window (16% at its
  centre), a deep radial **vignette** (canvas 0 → 46% darker at corners) and stronger grain.
- Dividers are replaced by space, tonal steps or ornament (a centred `· · ·` or a small fleuron
  between sections in long pages).

---

## 4. Texture

- **Paper grain:** an AGSL fractal-noise shader drawn behind every canvas and page: luminance-only,
  amplitude 2.5% (Paper), 1.8% (Ink, kept crisp), 4% (Lamplight), with a faint fibre direction. It is
  static (computed once per size into a cached layer), so cost per frame is a texture blit,
  far under 1 ms. Android 12 and older get a pre-baked noise tile instead.
- **A note's paper** (Appearance → Paper): drawn by the note's own scaffold over the grain and under
  the words, in Write, Read and full screen, in the theme's ink: **Laid** (fine ribs every 4 dp, a
  chain line every 120 dp with a 7 dp shadow either side, as laid writing paper shows) and **Cotton**
  (soft two-octave mottling and stray curved fibres, as rag paper). A tile computed once per paper,
  theme and density and repeated (`NotePaperTexture`). The darkest mark is at most 6% ink, less in a
  theme where ink or inkSoft text would drop under 4.5:1 over it (`NotePaperTest`).
- **Watercolour washes** (empty states): soft-edged blots with darker pooled rims.
- **Engraving:** hatching and stipple for illustrations; never stock clip art.

---

## 5. Iconography

A custom set, **Rhylotic Line**, replaces every Material icon.
- 24 dp grid, 20 dp live area, **1.5 dp stroke**, round caps and joins.
- **Slightly calligraphic:** strokes taper at one terminal (a thin second stroke shadows the main
  one, as a nib leaves a heavier downstroke), and curves are drawn by hand, not snapped to
  circles. Corners are softened, never sharp right angles.
- Metaphors come from the library and the desk: a quill for edit, a reading glass for search,
  a luggage label for tags, a wicker basket for trash, a portfolio for folders, a constellation
  for the Web, a brass compass rose for settings.
- Icons inherit `LocalContentColor`; the accent is only for the active item.

**App icon variants** (Settings → Appearance → App icon): the same mark recoloured on its own
ground (`tools/icons/icon_variants.py`): Paper (default), Ink (ice R and fountain-blue leaf on
blue-black), Lamplight (amber R on brown-black), Forest (sage R and lichen leaf on moss-black),
Oxblood (ivory R on oxblood). Each is a launcher activity-alias of MainActivity, exactly one
enabled; themed (monochrome) icons use the one mark. The picker shows each as the launcher will,
round-masked on its ground, the chosen one ringed in ink.

**Wordmark:** "Rhylotic" in Literata Light at display optical size, tracked −2%, with a swash
`R` whose leg ends in a leaf. **App icon:** the leaf-legged R in oxblood on ivory, set inside a
gilt hairline circle; monochrome version for themed icons.

---

## 6. Signature components

All live in `core:designsystem` and are the only versions used.

- **NoteCard:** raised paper, 18 dp radius, 20 dp inner padding; title in Title 3; preview in
  Body at `inkSoft`, two lines; metadata in small caps. Pinned notes carry a tiny gilt ribbon on
  the top-right edge rather than an icon. Press: scales to 0.985 with a spring and darkens
  1 tone. No dividers between cards: 10 dp gaps.
- **Chips:** pill, 36 dp tall (48 dp touch), Label type. Unselected: `sunken` fill, no outline.
  Selected: `accentWash` fill, accent text, leading ink-dot that springs in.
- **Buttons:** *Primary* is accent fill with a subtle top sheen and a 1 dp darker bottom edge
  (pressed: sinks 1 dp). *Secondary* is `raised` with the soft shadow. *Quiet* is text in accent.
  Heights 52 dp (primary) and 44 dp; radius 14 dp.
- **Places dock:** the one bottom bar, on Notes, Tasks, Web and Settings alike. They are tabs:
  each keeps its state, back always returns to Notes, none has a back arrow, and every place has
  New note in the centre so the places never shift sideways between tabs. A paper strip under a
  hairline, always the full width of the window (on tablets too), with four labelled places in
  Literata small caps. Its contents sit in a centred group at most 480 dp wide (about a large
  phone's spacing at the tablet's 1.2× labels), so on a wide window the places stay a compact set
  rather than drifting ~200 dp apart, and given the same primary they sit at the same x on every
  place at any width. The row is symmetric about the centre line, with New note on it: Notes and
  Settings are as wide as each other, and Tasks and Web, each pair as wide as its wider label
  needs, spare width shared equally. Labels grow with font scale to 1.3×, then step down until
  the row fits (never below normal size). New note keeps its visible label at every text size
  (it is the app's main action, and the empty list points at it by name); if mirrored pairs
  don't fit, each half is made as wide as the wider half needs (New note stays on the axis), so
  at 2.0× on a 360 dp phone every label, New note's included, holds at least 1.1×, 16 dp from its
  neighbours and 12 dp from the edges, and the dock stays one row, about 12% of a 640 dp phone. The current place is in the accent under a
  silk bookmark (16 × 12 dp) hanging from the top rule, centred on its cell, over a thin wash of
  the accent; no Material pill. Stacking (primary across, places two to a row) is only a fallback
  for screens too narrow for one row.
- **Primary action (New note):** a split button: one accent pill (80 × 34 dp) centred on the
  dock's centre line, split by a hairline on that line. The left half holds the icon and is the
  main button (tap: a new note; hold: the fan); the right half, a shade deeper, holds a chevron
  and is its own 48 dp button ("More ways to start a note") that opens the fan. The two 48 dp
  targets meet on the centre line, and the label NEW NOTE sits centred under the whole pill
  (tapping its right half, below the chevron's target, still starts a note), at every text size.
  The fan is a hand of index cards with a faint red margin rule, each slightly
  tilted, all on one centre line so their rules run down the hand as one line, springing up one
  after another (snapping into place under reduced motion): Quick
  capture (with its hint), From template, Photo, Voice note; slide to choose. Each card's foot
  tucks 12 dp under the card below (nearer the button, on top), so the hand is one continuous
  backing with no list text between cards, yet each card reads as its own: a fine edge all round
  (warm brown on Paper, the luminous top edge on Ink and Lamplight) and a soft shadow drawn under
  it (`stackedCardSurface`); a tucked card is taller by that much, so its visible
  face is still at least 56 dp. Icons grow with the labels, up to 1.5×. The scrim leaves the pill
  and its label lit: a warm brown at 55% on Paper, black at 84% on Ink and Lamplight (list text
  under it falls below 1.5:1). Each way is also a TalkBack action. While open, the label reads
  Close. Nothing floats over content: the list ends with breathing room.
- **Backup nudge:** a gilt notice slip: "Last backup 3 weeks ago" on one line, "Back up now"
  under it, in the theme's gilt darkened only as far as it needs to reach 4.5:1.
- **Crash notice:** on the launch after a crash, at the top of the notes list in the backup
  nudge's place (it stands in for the nudge: one notice at a time), never a system dialog. A gilt
  slip (gentle, not an alarm): the info mark in ink, "Something went wrong last time" in Literata
  15 sp semibold (as a card action's title), one `inkSoft` Body line saying a report was saved with no note text, then "Share the report"
  (semibold) and "Dismiss" as ink text buttons under the words, wrapping onto two lines at large
  text. Share opens the system share sheet with the report file; Dismiss deletes it.
- **Settings → About:** the last card, above the colophon: one caption line saying what Send
  feedback's file holds (and that it has no note text), then the "Send feedback" card action
  (quill icon, chevron), which reads "Preparing…" while the file is made.
- **Selection dock:** a long press on a note (card, compact row or tile) chooses it at once; while
  choosing, the places dock gives way to labelled actions (Pin, Move, Tag, Trash in danger) and the
  top bar reads "2 selected" in Literata, wrapping rather than truncating, then "Select all" as an
  ink text button and a More: Pin and Add to favourites first, side by side, each with a quiet
  caption line under its name saying what it does (see Pin and Favourite), then Duplicate, Export as
  Markdown…, Archive, Lock note… (Lock notes… for several), each with its leading glyph. Every row reads the chosen notes: Unpin
  when all are pinned, Remove from favourites when all are starred, Unarchive when all are archived
  (found with `is:archived`), and no Lock note… when all are locked. While choosing, the folder chips,
  New folder, Make a manuscript / collection and Sort / View rest (45% alpha, not tappable).
  Move opens the **folder picker** (below).
  Tag opens a raised paper slip above the dock (TAG 2 NOTES in small caps, a TAG field with a `#`
  prefix, the library's matching tags as chips, Cancel in ink and Add tag in the accent), never a
  dialog. Every change made to chosen notes is offered back on the ink slip with Undo.
- **Collection New bar:** a collection's New item ("New book") is a primary button centred on the
  dock's paper strip (hairline, grain, gesture inset), under the content, never floating over it;
  the views end 24 dp above it. It is the only New on the screen (the empty state has none of its
  own). Scrolling rows (the table's columns, the view and filter chips) fade at the edge while
  more follows; table headers wrap to two lines before an ellipsis.
- **Sheets:** paper sheet with grain, 28 dp top radius, a short gilt grabber, title in Title 2.
- **Dialogs:** a raised card centred over a warm 40% scrim, title in Title 2, actions as quiet
  buttons right-aligned, destructive action in `danger`.
- **Checkbox:** a rounded square drawn in ink; ticking draws an **ink tick** stroke (path trim
  0 → 1 over a spring) with a tiny blot at the end, plus a light haptic.
- **Switch:** an ink-and-ivory toggle: track `sunken`, thumb `raised` with shadow; on, the track
  fills with `ink` from the thumb outward: a setting, not the screen's primary action, so never the
  accent, and far from it in every theme (RGB distance 80 or more; Lamplight's gilt was 39 from its
  amber). Ink reaches 3:1 against the off track and the card in every theme; on the dark themes the
  thumb turns to the page's dark when on, so it stands out from the pale ink track.
- **Text fields:** no outlined boxes. A `sunken` well with 12 dp radius; label above in small caps;
  placeholder in `inkSoft` italics; focused: the well brightens and a 2 dp accent underline grows
  from the centre.
- **Chip rows** wrap onto a second line rather than scroll or clip, so every chip is whole at 2.0.
  A row that must stay one line (link suggestions and template placeholders in the editor's dock)
  scrolls instead: its chips are whole (never ellipsized) and its end fades into the surface behind
  it (`MoreEdge`, the same 40 dp fade as a collection's table) while more lies past the edge.
- **The Web's controls** sit over the chart's top left, each keeping star names out from under it:
  the mode chips ("Around this note" / "Whole Web") and a raised "Filter" action chip ("Filter · 2"
  while a filter is on); around a note, a 1 hop · 2 hops · 3 hops segmented control (2 by default);
  then the filter in force as chosen chips, "in Novel drafts" and "#research", each with a × that
  takes it away. The filter sheet lists folders as a tree (a folder takes its subfolders; checkbox,
  folder glyph, name, note count) and tags as chips; any number of each, folders and tags combined
  (research notes in Novel drafts). Choices apply at once, with "Showing 12 notes" under the title
  and "Clear" beside it. A filtered chart starts from the stars' places in the whole Web, so it
  thins rather than reshuffles. When nothing matches, the empty state says so and offers "Clear
  filter", with the controls still above it.
- **Task rows:** the checkbox (and priority flag) is centred on the title's first line, halfway up
  its capitals, so a wrapped title keeps its box beside line 1.
- **Tables (book style):** no grid or boxes. Header in small caps over a single 1 dp `inkFaint`
  rule; rows separated by space; numbers tabular, right-aligned; frozen first column with a soft
  fade where content scrolls beneath it.
- **Tables in Read:** the same book style, fitted to the page. Each column takes its widest cell
  (84–220 dp; a longer cell wraps at 220) when the table fits; when it doesn't, the columns share
  the page, each giving way in proportion to how much it has to give, down to its longest word
  (never under 48 dp unless its content is narrower), so long cells wrap between words and no word
  is ever cut. Only a table whose words can't all fit scrolls, and then its edge fades.
- **Empty states:** each has its own small engraved illustration (an open book, an empty vase,
  a magnifier over a blank page, a sleeping cat on a closed ledger, …), a Title 2 line and one
  sentence in Caption italics.
- **Top bars:** no bar chrome. Large Display title that settles into a compact Title 3 title on
  scroll (and starts compact at large text), over the grained canvas with a soft fade beneath;
  actions are bare Rhylotic Line icons, at most two (Search and a labelled More menu) on Notes.
- **Snackbars:** a small dark "ink slip" (Paper) or parchment slip (dark themes) with Label type.
  Every destructive change offers Undo on it for ten seconds, one slip at a time (a new one takes
  the place of the one showing): moves, trashing (also from a note's own page: the list offers it
  back), tags, pins, locks, deleting a folder, clearing recent searches, removing a saved search.
  Deletions that can't be taken back once done (Delete for good, Empty trash, Clear the activity
  list) leave the screen at once and happen only when their slip goes; in Settings, where there is
  no slip, the card itself says "Deleting 3 unused attachments." with an Undo card action.
- **Menus:** `RhyDropdownMenu` on raised paper, its rows `RhyMenuItem` (never Material's
  `DropdownMenuItem`): words in ink in the label face at 15 sp, rows at least 48 dp, a soft ink wash on
  press instead of a ripple, a 24 dp leading slot for a checkbox or icon, an optional small-caps aside
  on the right, and destructive rows (Move to trash) in `danger`.
  Per menu, icons on every row or on none.
- **Glossary (one name for one thing, in menus, buttons, snackbars and Help):**
  - **Move to trash**: the action on a note (menus, the note actions sheet, TalkBack actions);
    **Trash**: the place that holds trashed notes (the list's More → Trash), and the action's short
    label only where a word must be short (the selection dock's button, a swipe's word). **Delete
    for good**: the only permanent one, in the Trash.
  - **More options**: the name of every ⋮ icon button (a note's opens the note actions sheet; the
    notes list's opens its menu). With two on one screen, the second says what for: "More options
    for the selected notes", "More options for “Title”" (a card's hold). Never "More" alone, "Note
    options" or "More for …".
  - **Lock note…** (one note; "Lock notes…" for several) and **Remove lock**; never "Lock…" alone.
  - **Keep a snapshot…**: naming the note as it is now, from the note actions sheet and in Version
    history alike; **Name this version…** for a kept version.
  - **No folder**: where a note outside every folder is (Move pickers, Statistics, snackbars);
    **Top level**: where a folder inside no other is (a folder's Move).
  - **Pin** / **Unpin**, a control that flips its words; never "Pin to top". **Favourite** as a
    toggle (the note actions sheet's star); rows that flip say **Add to favourites** / **Remove
    from favourites**.
  - **Archive** / **Unarchive**; **Share…** opens the ways to share (Text, Markdown file, PDF,
    Picture, Print or save as PDF).
  - An ellipsis ends a label that asks for more before it acts (Share…, Status…, Lock note…), never one
    that acts at once (Archive, Version history).

---

### Writing tools (section 2) and finding things (section 4)
- **View switch:** "Write | Read" in words in the editor's top bar, a two-segment control as wide
  as its words; its labels hold at 1.3× text so the bar keeps one row on a 360 dp phone at 2.0.
  The place carries across: Read opens with the paragraph being written where its line was on the
  page (the cursor's, or the first line showing if the cursor is off screen), and Write comes back
  to that very line; if Read was scrolled meanwhile, Write opens at the block Read shows at its top.
- **Opening a note:** a note just made with New note opens with its title focused (keyboard up);
  Enter (or the keyboard's Next) at the title goes on into the text, the cursor at the start of the
  words after any front matter, and never puts a space or line break in the title. A note left while
  writing opens in Write again with the cursor where it was left (kept on the phone, never for a
  locked note); one left in Read, or opened from a search or a template, opens as before.
- **Note actions sheet (More options):** the editor's ⋮ ("More options") opens a `RhySheet`, fully
  expanded, scrolling when the text is large (`NoteActionsSheet.kt`; what it offers is data,
  `NoteActions`). Along the top, four buttons, each a 24 dp icon over a 12 sp label (held at 1.3×
  text so the four keep one row at 2.0 on 360 dp), 72 dp tall: **Pin** (reading **Unpin** on a
  pinned note, on the accent's wash with the pin in the accent), **Favourite**, a toggle (on: the
  wash and the star filled in gilt; TalkBack hears "checked"), **Share…** and **Note info**. Then small-caps sections (`RhySectionLabel`), each
  row 48 dp at least with a 22 dp `inkSoft` icon in a 24 dp slot and its words at 15 sp, the modes
  with a `RhySwitch` at the end:
  WRITE (Find and replace, Outline, Research or Hide research, Edit table with the cursor in a table,
  Comment on selection, Comments, Copy link to this paragraph), FOCUS (Writing session… or End
  writing session, Word goal…, Focus mode, Typewriter scrolling, Full screen; in Read, Drop cap in
  Read), LOOK (Icon and colour…, Status…, Appearance…, Add or Change cover picture, Remove cover
  picture), HISTORY (Version history, Keep a snapshot…), NOTE (Remind me…, Writing tools, Show in
  Web, Attachments, Open beside…, Save as template, Lock note… or Remove lock, Archive or
  Unarchive); then, after a gap, Move to trash in `danger`. A tapped row lets the sheet slide down
  first, then acts, so what it opens (another sheet, a slip, the photo picker) never rises under it. A row is offered only when it can act
  (an open locked note has no looks, goals, snapshots, reminders or template copy; a template
  can't be saved as one; Outline, tables, comments on words and Full screen only in Write). Insert
  table lives on the format bar and in Insert; printing is Share… → Print or save as PDF.
- **Undo and Redo:** beside the view switch while writing; they walk the writing view's own
  word-by-word history (kept across sessions), exactly as Ctrl+Z and Ctrl+Shift+Z do, and are drawn
  disabled (as an `IconButton` is) when there is nothing to take back. One keystroke is one step,
  whatever the editor did after it: Enter that continues or ends a list, a smart quote, dash or
  ellipsis all come back in one Undo. Read has no Undo: a version put back from Read opens the note
  for writing first, so Undo can take it out again.
- **A page that grows:** the writing view is always as tall as its lines, so in a note started empty the
  line being written follows the keyboard down the page and outline jumps have room to scroll.
- **Smart punctuation:** a straight quote typed straight after a dash closes when the line has speech
  open (“The coastguard, or—”) and opens otherwise (he said—“Stop.”).
- **Typewriter scrolling:** the line being written stays 42% down the visible page (above the
  keyboard when it is open), at the end of a note too: the page keeps room after its last line
  of 58% of what is visible, so the last line rises to the same place instead of sitting low and
  jumping once text appears below it.
- **Outline panel:** a sheet titled in Display type; one row per heading, indented 16 dp a level,
  higher levels reading stronger: parts and chapters (`#`) in the title cut at 18 sp semibold ink,
  scenes (`##`) at 16 sp medium ink, deeper levels at 15.5 sp regular `inkSoft`; the section's word
  count as "33 words" (no-break space) in small caps, beside the heading, or under it from 1.3× text
  so it never squeezes it; a short accent mark on the section under the cursor, and a six-dot drag handle in
  `inkFaint` (three rules read as a menu). Dragging lifts the row with a shadow (its subsections
  follow, dimmed) above the rows it passes; those rows step aside on a settle spring, opening the gap
  it will land in, and an accent rule with a dot marks the gap.
- **Find and replace:** "Find and replace" in More opens the slip with the replacement already out
  (Ctrl+F opens find alone). After Replace all the count's place says "Replaced 15" in `inkSoft` (not
  a red "No matches") until the text or the search changes, and the cursor stays among the words it
  was in (moved by the replacements before it). The query has a row of its own (the field takes the width, never under
  120 dp, Close at its end); "1 of 8" / "No matches" sits under the field with the arrows and More,
  so it never squeezes or covers the query (one row only on a window 600 dp wide at up to 1.3×).
  More opens a replacement field with Replace and Replace all as quiet buttons (beside it only while
  it keeps 120 dp there and text is at most 1.3×, else under it, ranged right), and Match case, Whole
  words and Regex as ink-dot chips; placeholders stay one line with an ellipsis, labels never wrap;
  a bad pattern, or one too slow for find's budget (Replace one included), says so in danger under
  them. While typing with find open the highlights stay, moved with the text (one the edit touched
  goes), until the next search lands; they never blink off at each keystroke.
- **Version history:** a sheet listing saved versions newest first with their time (the chevron
  beside it) and under it, across the row's whole width, a summary in small caps of how they differ
  from now by paragraph ("2 paragraphs changed · 1 cut", "1 paragraph added", or "Same as now").
  The summary is set like the editor's meta line: each part holds together and a line breaks only
  between parts, the dot giving way to the break. Compare shows the version against now paragraph
  by paragraph, pairing a paragraph with the one it became only when their words are still at
  least 40% alike (otherwise it is cut and the other written): words that are new since then
  underlined in `forest` on a forest wash, words cut since struck through in `danger` on a danger
  wash (both 4.5:1 on their wash). Words are compared without their spaces and only words are
  marked: a run of marked words never takes the space at either end. Its header is a short date
  ("Dec 18, 5:20 PM"; from another year the time moves into the summary) with the back arrow by
  its first line, pinned; the summary and the key scroll away with the cards. The cards take the
  room left between the header and Restore the whole version, which stays pinned under them (on
  screen at 2.0×; a tall phone's list runs to the button), and the list's foot fades while more
  lies below. The differences are worked out off the main thread; until then the summary reads
  "Comparing…" in `inkSoft`. Each changed paragraph has its own Restore, and Restore this version
  takes the whole text back (the title stays as it is); either is one undo step. The sheet opens
  fully, never half way. Besides the ten-minute versions, a change made all at once keeps the text as
  it stood just before it as a version, whenever the last one was taken: Replace all, moving a
  section in the outline, and restoring a version (so putting one back never loses words). An empty
  page is never kept as a version.
- **Margin comments:** the commented words carry a pale gilt wash and a short gilt mark in the
  margin beside their line; tapping the mark opens the comments sheet at that comment. A comment
  is written in an in-window slip (not a dialog) under the selection, labelled COMMENT in small caps,
  its words washed in gilt in the text while the slip is open, its placeholder on the cursor's
  baseline. A quote (on the slip and on each card) is small italic `inkSoft` with a 2 dp gilt rule
  beside it exactly as tall as its lines (the leading trimmed, so the rule starts and ends with the
  words); resolved comments
  fold away under "Resolved". A card's Edit, Resolve and Delete sit beside its date when they fit
  whole, else they fold into one More button (never a label broken mid-word). Locking a note
  deletes its comments.
- **Word goal:** set from More or by tapping the goal chip, in an in-window slip under the bar (as a
  comment is written, never a dialog over the writing view): WORD GOAL in small caps, the number in a
  `RhyTextField` (number keyboard), then Remove goal (when there is one) and Cancel in ink and Set goal
  in the accent, wrapping under each other at large text rather than squeezing. The goal is written
  into the front matter above the words; the cursor moves with the words it was in.
- **The editor's header (chip row):** under the title, the meta line ("Edited 2 min ago · 66 words";
  the count left out when the goal chip shows it), then one wrapping row of small chips instead of a
  stack of lines, in this order: the note's mark (`LookMark`, its icon in its colour), its status
  pill (the card's `StatusPill`), the gilt star (16 dp) when it is a favourite, the word goal (a
  16 dp ring, accent on a faint track, forest once reached, and "66/3,000" in small-caps tabular
  figures), a writing session running here (a forest ring and the time left, "13 min", then Pause
  or Resume in ink as the chip's other half: one pill, square where the halves meet, neither half
  drawn over the other), the reminder (the bell and "Tomorrow 9:00 AM", in danger once passed),
  while writing the day's words (a quill and "312 words today · 4-day streak"), then the note's
  tags (#tag chips, a tag from the text greyed) and Tag to add one. Each settings chip is a 36 dp
  `sunken` pill inside a 48 dp target, 6 dp apart; the row wraps between chips, never inside one,
  and a chip's words never wrap. The chips' words follow the system text size to 1.5× and no
  further (as the format bar's labels stop at 1.3×), so at 2.0× on a 360 dp phone a note with a
  goal, a session and a reminder keeps its first line of words in the top half of the screen.
  Each opens its slip: the mark Icon and colour, the pill Status, the goal Word goal, the session
  its slip (its words, Pause, End session, Close), the bell Remind me; the star and the day's words
  are marks, not controls. TalkBack hears each as one phrase ("9 of 3,000 words", "Session, 13 min
  left, 180 of 500 words", "Reminder, Tomorrow 9:00 AM, every week").
- **One slip at a time:** the slips under the bar (word goal, reminder, icon and colour, status,
  appearance, snapshot, writing session and its summary, a comment being written or edited) are
  one state: opening one, from a chip or from More, puts away the one that was open. Find and the
  long-sentence marks are bars over the text (one or the other); opening either puts the slip away,
  and opening a slip puts them away, so only one thing ever sits between the bar and the words.
- **Syntax in Write, per element:** Markdown's punctuation is folded (zero width) everywhere but
  where it is being edited, as Obsidian does it: an inline element's marks (`**`, `*`, `==`, `~~`,
  `` ` ``, `[[ ]]`, `[ ](url)`, a footnote's `[^ ]`) show only while the cursor or selection
  is inside or touching that element; the rest of its paragraph stays folded. A selection across two
  elements shows both. **Revealing never changes the layout:** a revealed mark still takes no room
  (the same zero-width span as a folded one, over the same characters), so every line keeps its
  breaks, every word its x and the paragraph its height, and Write with the cursor in a bold run is
  Read pixel for pixel apart from the marks. The marks are drawn by the editor, raised and small:
  72% of their words' size, in the bold cut, `inkSoft` (small, so they need text contrast), their
  ink centred in the leading just above the line's capitals (0.32 em over the cap height). Each
  sits over its own element's edge, an opening mark from the start of the words, a closing mark up
  to their end; a long mark (a link's `](url)`, an alias's `[[Page|`) is drawn short, `](…)`, until
  the caret is in it. With the caret in a run of marks, the run is split at the caret: what comes
  before the caret is drawn left of it, the rest right of it (whole, cut with an ellipsis only at
  the page's edge; another element's mark it would run into waits), so `|**word`, `*|*word` and
  `**|word` can be told apart though the layout gives them one x. The arrow keys, Shift+arrows,
  Backspace and Delete go through revealed marks one character at a time (the platform would jump
  over, or delete, a zero-width span whole); a tap either side of the marks' x puts the caret on
  that side, with the word tapped. Block markers (`> `, a list's `- `) show on the whole cursor line, since they don't re-wrap
  the words; a heading's `#`s on the cursor line take no room and hang, faint, in the page margin
  left of its words (shrunk to fit the margin), so the heading doesn't move. Only the marks of elements entered or left are restyled as the cursor moves, and
  when lines above the cursor fold or unfold the page scrolls by as much, so the words under the
  finger stay put. The text itself never changes.
- **The title's echo in Write:** a note whose body opens (after any front matter) with a heading
  that says the same as its title (`# The crossing` under "The crossing"; compared as Read compares
  them) is folded away entirely while the cursor is elsewhere: its characters hidden and the line no
  height at all, as Read leaves it out, so the first paragraph sits under the tags exactly where
  Read puts it. Nothing is removed; arrowing up into it shows it as an ordinary heading.
- **Front matter in Write:** the note's leading `---` block (status, icon, colour, font, width,
  goal, reminder, cover, tags…) is its settings, not prose, so while the cursor is elsewhere it
  folds to one quiet line in its place: "Properties · 7" in small capitals, 80% of the body size,
  `inkSoft`, a body line high (the rest of the block hidden, no height at all), with the first words
  right under it. A tap on that line, or the cursor arrowed into the block, opens it raw for editing:
  its lines small (82%) in the mono cut and `inkSoft`, its `---` fences faint; leaving it folds it
  again (the page scrolls by as much, so the words under the finger stay put). Only spans change:
  the text, offsets, undo and a long note's window are the note's. Enter at the title goes to the
  first line after the block (making one if the note is only front matter), and Backspace at the
  start of the words never joins them to the closing `---`. A block whose lines aren't properties
  (prose between two rules) is left as it is. The chips under the title show what it holds: when
  every property in the block is one a chip shows (status, icon, colour, goal, reminder), the folded
  block takes no line at all and the words start the page; any other property (font, aliases…)
  brings back the quiet line, so nothing is ever out of sight. Each chip's slip edits its property.
- **Write's blocks are Read's:** a Write screenshot and a Read screenshot of the same note are the
  same apart from the cursor's syntax (and Read's fold chevrons); `WriteReadParityTest` holds every
  block's first baseline within 2 px of Read's and checks no syntax glyph is drawn off the cursor.
  - *Headings:* Read's type: 26 and 23 sp Literata title (regular), then small capitals at 14.5 sp,
    then italic 16 sp; each in a row at least 48 dp tall with its words centred.
  - *Lists:* rows step at 1.3× the leading in both (half the extra above a row's first line, half
    below its last; a wrapped row keeps the text's leading). A task's box is the design system's
    checkbox (rounded square outlined in `inkSoft`; ticked, `accentWash` with an `accent` edge and an
    ink tick) at 1.26× the body size (22 dp at 17.5 sp), at the margin, halfway up the first line's
    capitals; the words start 1.8× the body size in, and a wrapped task's later lines hang under them.
    Read's box keeps a 48 dp touch target without taking that much room.
  - *Quotes:* the hanging quote in both: italic `inkSoft`, indented 1.26× the body size (22 dp), a
    large “ in the display cut and the accent at 55% hung in the indent beside the quote's first
    line (its ink top on the capitals, 5 dp from the words), shrunk to fit the indent; later lines
    of the same quote carry no mark.
  - *Code:* a `sunken` well with 12 dp corners and a 2 dp accent rule (50%) down its left edge, Plex
    Mono at 14.5 sp on a 22 sp pitch, inset 18 dp, 14 dp above and below. In Write the fences fold
    away (the fence lines become the well's equal top and bottom padding) and show, faint, only
    while the cursor is somewhere in the block.
- **Tables in Write:** off the cursor a Markdown table is drawn as Read's book table: columns
  aligned (figures to the right, as Read sets them, or as the divider row says), each column at
  least Read's 84 dp with Read's 18 dp between them when there's room, the header in small capitals
  (medium, 12.5 sp, `inkSoft`) in a 24 dp row, body cells at 15 sp in 33 dp rows, no pipe glyphs and
  no vertical rules (the pipes become space), the divider row Read's 1 dp rule of ink at 55% under
  the header, and a hairline closing the last row. Only drawing: the text is the Markdown, untouched.
  The cursor's row stays in the grid too: only the cell being edited shows syntax (its inline marks,
  and its pipes drawn faint in the gaps beside it, so nothing moves); typing in it can widen its
  column, as the same words would in Read. Without room for Read's widths the gap closes up to 0.6× the text
  size before the grid gives up (so a four-column table of short words is a grid on a 360 dp phone).
  A table too wide even then stays as text with faint pipes, but its divider row is still drawn as
  the rule under the header, never as raw `|:--|--:|`.
- **Footnotes, highlights and callouts:** `==highlight==` reads as a marker wash; footnote
  references are raised figures numbered by first use, their definitions gathered under a "Notes"
  rule at the end; `> [!note]` callouts are a tinted slip with a small-caps label.
- **Table editor:** drawn over the editor (the text stays underneath so its undo history
  survives): cells as wells in a grid that scrolls sideways edge to edge with the gutter as its
  margin, each column as wide as its longest cell (88–300 dp), aligned as the column is; a longer
  cell wraps onto more lines within 300 dp, its well growing taller (a row is as tall as its tallest
  cell; a line break typed into a cell becomes a space). A column may widen while you type in it but
  never narrows under the cursor; it settles when you leave it. While
  columns lie past the edge it fades as a collection's table does. Header wells are sunken on
  Paper and a step lighter than the cells on the dark themes. Under it, sections named by what
  they act on (the row's first cell, the column's header: "CHAPTER"): add a row below or a column
  right, move it with both arrows in one well, delete it; what can't apply isn't shown (the header
  row never moves or goes); then the column's alignment. It writes the table back as one edit.
- **Images:** an image line reads as the picture once the cursor leaves it, at Small, Medium,
  Large or Full (33/50/75/100%) chosen from one segmented control attached under the line (the
  text makes room, so it covers nothing): one pill track (sunken on Paper, a step lighter than the
  page on the dark themes so it reads as raised, never a hole), the chosen size in the accent wash
  and semibold. The four share one row whenever their names fit (any phone at 1.0×); at large
  text two and two, never one alone. With its alt
  text as an italic caption close below; the same in Read. Under Lamplight pictures are drawn at
  0.85 brightness, in Write and Read, so a white page doesn't glare: the note's cover and a
  collection card's picture cover too.
  A picture is decoded no wider than the page it is shown on, off the main thread; until it arrives
  its line holds a plain block of the code well's wash (`sunken`) in the picture's own proportions
  and rounded corners, so nothing moves when the picture takes its place.
- **Format bar:** docked, not floating: the tools on one opaque paper strip under a hairline,
  the full width, flush with the gesture bar or the keyboard; the page ends at its top. The tools
  themselves keep to the reading column, centred under the text.
  Its start is the **Insert** button, a + in a small sunken disc (the accent wash while the Insert
  menu is open), which stays put while the tools scroll sideways beside it. The tools are one
  row in three groups, a short faint hairline between them: the words (H1, H2, H3 set as small
  capitals, Bold, Italic, Underline, Strikethrough, Highlight, Inline code), the blocks (Quote,
  Bulleted list, Numbered list, Checklist, Indent, Outdent) and things put in (Link to a note, Web
  link, Divider, Table, Callout, Code block, Footnote, Date and time, Tag). Every tool is a 48 dp
  Rhylotic Line icon in ink with its name as its content description; the row's end fades
  (`MoreEdge`) while more tools lie past it. A tool acts on the selection (emphasis, links) or on
  every line the selection touches (headings, lists, quote, indent), and is one step Undo takes
  back: an outside change never joins the word typed before or after it. Highlight opens its
  colours in a row above the tools (HIGHLIGHT in small caps, a 28 dp swatch of each wash in a
  48 dp target, then None), and goes once one is chosen.
- **Underline and highlight colours:** underline is `<u>words</u>` and a coloured highlight
  `<mark class="green">words</mark>` (`==words==` stays the default yellow): the HTML any Markdown
  app shows, so they round-trip. The tags fold away like any mark; Write and Read draw the words
  underlined (the platform underline, not the accent-tinted link rule) or on the colour's wash.
  Five washes (yellow, green, blue, pink, purple), pale on Paper and deep on Ink and Lamplight,
  each keeping the ink at 7:1 or more (`HighlightContrastTest`); the default `==` wash is the
  yellow (it was the gilt wash, which read as steel-blue on Ink).
- **Insert menu:** opened by the format bar's + or by typing `/` at the start of a line, in the
  dock above the format bar (in the window, never a dialog over the text). INSERT in small caps
  (INSERT · “tab” while a slash command filters it) with a close × at its end; then the items, an
  icon in ink and its name in the label face, each row at least 48 dp, two to a row on a phone
  and one at large text, a soft ink wash on press. At most 236 dp tall; when more lies below, its
  foot fades into the dock's paper. Typing after the slash filters by any word of an item's name
  or its other names ("/draw" finds Sketch, "/latex" Maths); nothing found says so in caption
  italics. Esc, Back, × or deleting the slash puts it away (an Esc'd command stays shut on its
  line). An item chosen from a slash command replaces the command in the same edit (one Undo).
  Items: Image, Camera, File, Audio recording, Sketch; Table, Callout, Toggle section, Divider,
  Maths; Link card, Embed a note (`![[` and the link suggestions), Template snippet, Today's date.
  Three items open a page of the menu in its place, headed by a back arrow and the page's name in
  small caps: Link card (a `RhyTextField` for the address, "Reading the page…" while it is fetched,
  Add card in the accent), Template snippet (the templates as menu rows, the category as a
  small-caps aside), Audio recording (the running time in tabular figures, Cancel in ink, Stop in
  the accent).
- **Attachments from Insert:** a picture or photo is a picture line (`![](att:id)`), any other
  file a link `[📎 name](att:id)` and a recording `[🎙 Voice recording, 0:12](att:id)`, as
  Capture writes them; tapping such a link in Write or Read opens it in the phone's viewer or player.
- **Sketch sheet:** over the page in the same window (as the table editor is, so the note's
  editor and its Undo stay alive under it): "New sketch" in the display cut, a caption line, the
  tools (Pen, Pencil, Highlighter, Eraser as 40 dp discs, the chosen one in the accent wash), a
  hairline, Undo stroke and Redo stroke; five inks as 26 dp swatches in 48 dp targets (the chosen
  one larger, ringed in the accent); then the paper, 4 : 3, Paper's raised ivory in every theme
  with 14 dp corners and a faint edge; Cancel (ink) and Done (accent) under it. A stylus draws
  heavier as it presses (a pen from 35% of its width, a pencil from 60%); a finger draws evenly;
  the highlighter lays one translucent path, the eraser clears. Done keeps the picture as a PNG on
  the paper's ivory (so it reads the same in every theme and in other apps) and its strokes beside
  it as `<id>.strokes` (plain text, versioned); the picture line shows it inline in Write and Read
  like any picture. On its line in Write the size control gains "Edit sketch" (quiet, ink, with
  the sketch icon); in Read tapping the sketch opens Write with its sheet. Done after editing puts a
  new picture in the same line (one Undo step).
- **Toggle sections:** `> [!toggle]- Title` (Obsidian's foldable callout: `-` starts folded, `+`
  open; any callout kind may fold). In Write it is a callout slip; in Read the title on a 48 dp
  row with a chevron, the text under it shown or folded by a tap; a toggle has no wash, only a
  faint 2 dp edge at its left, other kinds keep their colours.
- **Maths:** `$$` on lines of their own round LaTeX (`$$…$$` on one line too). In Write the
  block is a code well (as a fence). In Read it is typeset on the phone by a small typesetter
  (`MathText`): one centred line in the reading face at 1.1×, letters italic, figures and
  operators upright, scripts raised and lowered, Greek, operators, relations and arrows,
  `\frac` as a shilling fraction, `\sqrt`, `\text`. What it can't set (matrices, environments,
  unbalanced braces) is shown as its source in a code well labelled LATEX in small caps.
- **Link cards:** `> [!link] [Title](url)` with the page's description on the next quoted line,
  fetched once when made (never again; offline, titled from its address). In Read a raised card:
  a globe in `inkSoft`, the title in the accent (two lines at most), the description in body
  `inkSoft` (three lines), the site in small caps; the whole card opens the page.
- **Selection menu:** with words selected, the platform's floating menu (Cut, Copy, Paste,
  Select all) gains the writing tools, in this order: Format, Look up, Link to a note, Make it a task,
  Comment, Copy as Markdown, Search for it (what doesn't fit goes behind the menu's own overflow).
  The selection is kept through each: Format opens a slip over the format bar (FORMAT in small
  caps, then Bold, Italic, Underline, Strikethrough, Highlight and Code as named action chips that
  act on the words still selected, a close × at its end; the row scrolls with a fading end rather
  than wrap); Link to a note makes the words `[[words]]`; Make it a task makes each touched line
  an open task (a bullet becomes one); Copy as Markdown copies the words with the whole of any
  element they cut into (selecting the visible "fresh bread" of `**fresh** bread` copies the
  marks too); Search for it opens Notes searching every note for the words. Each edit is one Undo step.
- **Note info:** More options → Note info (a top button of the note actions sheet), a sheet as the outline is:
  "Note info" in Title 2 with the note's title in caption italics under it; then facts set like a
  colophon, each its name in small caps over its value in body: Created and Edited (weekday, date
  and time), Folder (the path, "Work › Boats", or "Not in a folder"), Tags, Length ("1,204 words ·
  6,830 characters · about 5 min to read", at 230 words a minute). Then sections under overlines
  with their counts (LINKS OUT · 2): links out and Linked from as accent italic rows (48 dp) that
  open their note, Attachments as rows with a kind icon, the name and its size in small caps
  (tapping opens it), and Versions ("7 saved versions." with Version history as an ink text
  button). Counts are worked out off the main thread; the folder and files are looked up after.
- **The writing column on wide windows:** Write sets its text in the same 620 dp reading column as
  Read, centred (equal margins), while the whole width still scrolls. The find slip, a comment being
  written, the picture size control and the format bar's tools stand over or under that column
  (`Modifier.readingColumn()`); strips and the dock run the full width. Beside the notes list the
  pane is narrower than the column, so the text simply takes the pane with the gutter.
- **Long notes in Write:** a note over about 5,000 words opens in Write at the cursor (not at its
  title), and the paragraphs around what is on screen are loaded as you scroll or type, a few
  screens ahead, so nothing visibly loads. Find, the outline, comments, undo, word counts, Select
  all and Copy still act on the whole note.
- **Keyboard shortcuts (Ctrl+/):** a sheet set like a reference card: each row at least 48 dp with
  8 dp between, the name in reading type taking the width (it may wrap), the keys in small caps
  on its first line's baseline; the card scrolls at large text rather than crush its rows.
- **Quick switcher (Ctrl+P):** a raised card near the top over a dim scrim: a field (its placeholder
  one line, ending in an ellipsis before it would wrap), then notes
  matched by fuzzy title (matched letters in the accent), newest first; "Create “…”" when nothing
  matches; `>` turns it into commands, each with its shortcut in small caps (under the name from
  1.3× text, so names keep their line). Names wrap to two lines before an ellipsis; a row's icon is
  centred on its name's first line, not between two. Saved searches
  and Today's note are commands too.
- **Unlinked mentions:** under a note in Read, other notes that name it in plain words, each
  sentence quoted with the name in bold and a quiet Link that turns just that mention into a link.
- **Block references:** "Copy link to this paragraph" gives the paragraph a `^id` and copies
  `[[Note#^id]]`; such a link reads "Note › words…" (the paragraph's first five words, looked up
  from the note; just "Note" until found) and opens the note at that paragraph.
- **Search operators:** `#tag`, `in:folder`, `title:`, `-word`, `has:task|done|image|link|comment`,
  `is:pinned|locked`, `before:/after:/on:` (with today, yesterday). Under the field each operator is
  a chip in plain words ("open tasks", "edited since 2026-12-01") with × to take it out. Search
  tips open in place: examples in Plex Mono in one column, meanings in italic beside them
  (stacked at large text), each tappable. The Search tips / Hide search tips button is pulled left
  by its inner padding so its words start on the same edge as the tips and RECENT.
- **Saved searches:** "Save search" beside the chips (a star; "Saved" when it is); with the field
  empty they are listed first under SAVED, each with ×, above RECENT.
- **Daily notes:** titled by ISO date (sorts, links, imports from Obsidian/Logseq) in a Daily
  folder, but read as words: cards say "Saturday 19 December 2026"; in Read that is the note's large
  title, with the ISO date (its identity) in small figures under it, and in Write the ISO title stays
  the editable field with the date in words under it. The calendar
  strip shows one week, Monday first: weekday in small caps, the date in tabular figures in a 36 dp
  circle (ringed for today, filled with the accent for the day open), a gilt dot under days with a
  note, arrows for weeks and "This week" to come back. Numbers hold at 1.35× text so seven circles
  fit a 360 dp phone. Today's note: the list's menu, Ctrl+D, or the quick switcher.


### Manuscripts (section 3)
- **A manuscript is a folder:** its subfolders are chapters, their notes scenes; a note placed in the
  manuscript itself is a chapter of one scene; one subfolder may be the research folder, kept
  beside the draft and never compiled. Making a folder a manuscript (a chip beside "Make a
  collection") changes no folder or note; only the order is stored. "Stop being a manuscript" leaves
  every word where it is. A manuscript's own chapter or research folder never offers "Make a
  manuscript" (no book inside a book): its chip reads "Open the manuscript" and opens the book.
- **Binder:** the folder's name in the bar, the author in italic, then one small-caps line: words,
  share of the target, chapters, scenes; a hairline fills with the accent toward the target (with no
  target, a quiet accent "Set a word target" in its place). A Binder | Corkboard switch. Chapters are headings in Display 22 sp with their word count; scenes are
  rows (title, synopsis or opening words in italic, words in tabular figures), each chapter and scene
  ending in the outline's six-dot grip in `inkFaint`. "Rearrange chapters and scenes" (More) puts
  accent up/down buttons in the grip's place until Done; TalkBack offers Move up / Move down on each
  row at all times, and on scenes Move to the previous / next chapter (the grip is hidden from it). Research is listed last under a
  small-caps heading, in `inkSoft`. On wide screens the column stays 880 dp at most, centred.
- **Corkboard:** each chapter's scenes as index cards: the title, a red rule under it (wherever it
  ends), the synopsis (front matter `synopsis:`, else the opening words) on faint ruling, a status
  from `status:` in accent small caps and the words. Cards are at least 150 dp (scaled with the text
  size, so one a row at 2.0) and share the width evenly.
- **Dragging (binder and corkboard):** a long press on a scene row, card or chapter heading lifts it
  (dragging a grip lifts at once): it rides under the finger at 1.03× on a deeper shadow (the card's
  `raisedSurface(lifted)`, the row's 6 dp shadow on `raised`), while the rows or cards it passes step
  aside on the settle spring to open its gap: in the binder the outline's accent rule with a dot, on
  the corkboard a card-sized slot with a dashed accent outline on a 6% accent wash. Scenes move within
  and between chapter folders (the note moves into the other chapter's folder); a lifted chapter takes
  its scenes with it. Near the top or bottom edge the list scrolls under it. Release saves the order,
  which shows at once; a tick of haptics as the gap moves, a long-press thump on lift.
- **Author and target:** "Author and target…" in More (or "Set a word target") opens a slip at the
  top of the binder, in the window (no dialog): a raised paper slip with a small-caps label, Author
  and Word target fields (`RhyTextField`; the target takes "90,000", "90 000" or nothing for none, and
  its help line shows the progress it would read, or what's wrong in the danger tone), then Cancel
  and Save as text buttons at the end.
- **New chapter / New scene:** New chapter in a bar under the content (the dock's paper), never
  floating. New scene belongs to its chapter: every chapter folder ends in a quiet accent "+ New
  scene" row under its scenes in the binder, and a card's place outlined in faint dashes ("+ New
  scene" in accent) after its cards on the corkboard (as tall as the cards beside it, 72 dp alone).
  A one-note chapter takes none (it is a note).
- **Compile:** a sheet: PDF (the system print dialog: Save as PDF or a printer; pictures included),
  EPUB or Word (saved where you choose, pictures included: in EPUB each picture once in
  `OEBPS/images/`, a figure with the caption as alt text and under it; in Word an inline drawing the
  width of the text block, or the share `|60` asks for, never taller than the page, with the caption
  in italic under it; a picture that can't be read leaves its caption in brackets); a title
  page, scene titles (a working draft) or none (a reading copy), and the mark between scenes
  (⁂, * * *, #, §). The sheet opens with the last compile's choices (kept in the manuscript's plan).
  Books are set as books: chapters on new pages, first paragraphs flush and the rest indented, front
  matter left out. PDF pictures are scaled as EPUB and Word scale them (at most 1800 px on the long
  edge, transparency kept). Every EPUB is valid: with no chapters the title page is there even when
  switched off; the language (`dc:language`, `xml:lang`, Word's proofing language, the PDF's
  hyphenation) is the app's; characters XML can't hold are taken out of the text.
  Locked scenes are left out (their text is sealed): the sheet's summary says "· 2 locked", and
  Compile first asks, in place of its button, with a danger notice naming them ("2 locked scenes will
  be left out: … Unlock them to include their text.") over Don't compile / Compile anyway. With
  nothing to compile (no chapters, or every scene locked) the button is disabled with the reason
  above it in caption `inkSoft`.
- **Research beside the draft:** in the editor, a note of a manuscript (a scene, a chapter note or a
  research note) whose research folder holds other notes has "Research" in More, and Ctrl+R. From an
  editor 840 dp wide it is a pane beside the writing column: a sheet of page paper lying to the right
  (lifted, 22 dp corners, as the open note lies beside the list), a third of the width (300–400 dp),
  so on a 1024 dp window the column keeps its 620 dp measure. Narrower it is a sheet in the window
  (not a dialog) over the editor, 88% of the height, on the shade; the keyboard steps away while it is
  up and comes back with the caret where it was. Both read the same: "Research" in Display 24 sp with
  Close; the notes as rows in the reading face at 16 sp (`inkSoft`, the one shown in ink with a short
  accent mark, as the outline marks your section; a locked one carries a lock and is never read),
  taking at most 38% of the height and scrolling on their own; a soft rule; then the chosen note's
  title in Display 22 sp with Open (to the note itself) and its text in the reading view, scrolling
  on its own. The writing under it is never rebuilt: caret, scroll and undo history stay; where the
  pane narrows the text and it rewraps, the line being written keeps its place on screen. TalkBack:
  the pane is titled "Research"; rows are buttons, the one shown selected.

### Filling the gaps (section 4)
- **Import from Markdown and Obsidian:** Settings has a "Markdown and Obsidian" card under the
  Libraries 2 one, the same `SettingsCard` with one full-width secondary button ("Import a vault or
  folder…", the system file picker for a .zip). Settings is not the editor, so its steps are the
  import's dialogs, as Libraries 2's are: working (ink dots and a line), a preview titled
  "Import “Garden vault”?" (counts in Title 3, one line on what it is and where it goes, a note on
  notes brought in before), then the report titled "Imported “Garden vault”": Added, Updated and
  Skipped as rows (the word in the reading face, its figure in tabular lining figures at the end),
  a caption saying what skipped means, the attachments copied. Anything read differently from how
  it was written is listed under READ WITH CARE (small-caps label): the file's path in ink and what
  was done in caption italic `inkSoft`, at most 12 and then "and 4 more, all kept". The vault comes in
  as one folder named after it with its own folders inside (never a folder of only pictures, and
  never `.obsidian`, `.trash` or other hidden folders); front matter stays as written except `tags:`,
  which become the note's tags; `[[links]]` by path become links by title (headings, block ids and
  aliases kept), `![[note embeds]]` stay, and pictures and files point at their copies in the app
  (`![](att:…)`, `[📎 name](att:…)`); code is never rewritten. Importing again updates what changed
  there unless it was edited here; a note already here word for word is skipped.

- **Attachments manager:** Settings → Storage opens it ("Attachments", the card's first action), and
  so does a note's More options → Note → Attachments (shown only when the note has some; it lists just that note's,
  under a chosen chip "In “North bed”" whose × shows them all, the name giving way before the ×). A
  top bar "Attachments" with a back arrow; under it one small-caps line ("4 attachments · 4.4 MB ·
  1 unused", set as a `DotLine`: parts hold together, a line breaks only between them and the dot
  gives way to the break), then filter chips (All, Pictures, Recordings, Files, and "Unused · 1" when
  any are). Each attachment is a raised card: a 56 dp thumbnail (a picture cropped square, under
  Lamplight's 0.85 brightness; anything else its Rhylotic Line glyph on the sunken well), the name in
  Title 3 (up to three lines), a `DotLine` of type, size and date in small caps, an "Unused" tag
  (small caps in ink on a sunken pill: quiet, since nothing is wrong), then USED IN and each note as
  a 48 dp row (note glyph, the title in ink; a trashed note's in `inkSoft` with "(in the trash)") that
  opens it. Tapping the card opens the file in another app; its More holds Open, Rename… and Delete
  (danger). Rename is a slip inside the card (NAME field, Cancel in ink, Rename in the accent), not a
  dialog. Delete takes the card away at once with an ink-slip snackbar ("Deleted “IMG_2041.jpg” · 1
  note used it", Undo); the file goes only when the snackbar does (or the screen is left). While
  locked notes are closed nothing is called unused, and a caption says why. Empty: the inkwell
  engraving, "No attachments yet" and one caption.

- **Statistics:** the notes list's More → Statistics (a chart glyph, after Today's note). A top bar
  "Statistics" with a back arrow, then: THIS WEEK over the week's words in Display figures (tabular
  lining) with "words" in caption italic; three raised tiles in a row (Today, Streak, Longest: a
  small-caps label, the figure in Title 2, its unit in caption; two and one at large text); WORDS PER
  DAY: a caption, the chosen day as a `DotLine` in ink small caps ("Today · 312 words"), then the
  chart: the last 30 days as thin `forest` bars (2 dp apart, 4 dp rounded tops on a square foot) on
  an `inkFaint` baseline, a day with nothing a short faint tick, the chosen day (today at first) in
  the accent as the one selection; a faint line at the best day's height; under it the first date,
  "Most 1,480" and "Today" in small caps. Tap a bar to choose its day; TalkBack reads a summary and
  steps days with Previous day / Next day. One series, so no legend. Then ALL NOTES (notes · words),
  FOLDERS ("Each with its subfolders": the name in the reading face, notes in small caps, the words
  at the end, a 3 dp `forest` share line on a faint track, the biggest folder full), and MANUSCRIPTS
  (the same rows, "65% of 90,000" and the line toward the target). Words per day are the words added
  while writing, as the session line counts them; totals are counted off the main thread.

- **Reminders on any note:** "Remind me…" in a note's More options → Note (not for a locked note), or a
  tap on the reminder chip, opens a slip under the bar in the window (as the word goal's, never a
  dialog over the writing view): REMIND ME in small caps; one-tap chips ("This evening" while there
  is still one, "Tomorrow morning", "Next week": 6 PM, 9 AM, the coming Monday at 9, never tomorrow
  twice); the daily notes' week strip to choose the day (the day chosen filled with the accent, days
  past not taken); the time in a `RhyTextField` labelled TIME taking it as people type it ("8:30 am",
  "18:00", "noon"), a quarter of an hour back and on beside it; REPEAT as chips (Once, Daily, Weekly,
  Monthly, Yearly); then the reminder in words in caption ("Tomorrow 9:00 AM · every week", or in
  danger "That time has passed"); Remove reminder (when there is one) and Cancel in ink, Set reminder
  in the accent, wrapping under each other at large text. The slip scrolls within 72% of the window.
  It is kept in the front matter (`remind: 2026-12-21 09:00`, `remind-repeat: week`). Under the title
  it is a chip in the header's row: a bell (Rhylotic Line, a brass desk bell) and "Tomorrow 9:00 AM"
  in small caps `inkSoft`, in danger once its time has gone ("Reminder passed" to TalkBack). On a note card the colophon carries the bell and the
  time in small caps (danger when passed), wrapping at large text rather than cut. The notification
  (channel "Reminders", shared with tasks) is titled with the note, opens it, and offers Done: a
  repeating reminder moves to its next time still to come, a one-off is taken away.

### Making it yours (section 4b)
- **Settings → Appearance:** Theme, as a grid of live miniatures three abreast (two at large text),
  each at most 104 dp wide: the theme's canvas with its lamp glow and vignette, a raised card with
  ink and soft-ink lines, a selected row's wash and the accent's pill, all in the accent chosen for
  that theme; the chosen one has a 2 dp accent border and its name in the accent; Follow system is
  split diagonally between Paper and Ink. Then **Accent**: a caption naming the theme and the
  accent in use ("For Midnight: … Now Moon gold."), and the theme's accents as 40 dp ink wells (the
  accent on the theme's own page), the chosen one ringed in ink, each named under it. Reading font
  as before, then **App icon** (above).
- **Help and customising** is Settings' first card: Help ("Search the guides") and Customise
  ("Swipes, dock order, editor toolbar") as `RhyCardAction`s.
- **Customise** (its own page, top bar with a back arrow): three `SettingsCard`s.
  SWIPE ON A NOTE: a caption, then Swipe right and Swipe left, each a row of chips (Pin, Move, Trash,
  Nothing; the chosen one in the accent wash), and the two sides as the list will show them (the
  real `SwipeBackground`s). DOCK: a caption, the real dock in the chosen order as a preview (read to
  TalkBack as one line), then a row per place with 48 dp chevrons left and right (a chevron that
  can't move is `inkFaint`), and "Back to the usual order" when it isn't. EDITOR TOOLBAR: a caption,
  the strip of shown tools as it will look, a rule, then a row per tool (its glyph, its name, up and
  down chevrons, a switch that shows or hides it; a hidden tool's name in `inkSoft`), and "Back to
  the usual toolbar". At large text each row's name takes the width and its buttons sit under it.
- **Swipes on a note card** show the action that direction does, on its own side: Pin in gilt's wash
  (the pin and "Pin"/"Unpin" in gilt on dark themes, `onGiltWash` on light), Move in forest's wash
  (the move glyph and "Move"), Trash in danger's wash; Nothing turns that direction off. Move opens
  the card's own folder menu and springs back; Trash keeps its Undo snackbar.
- **Help** (Settings → Help): a top bar "Help", a search field ("Search the guides"), a small-caps
  count ("40 guides") with Show tips again in ink beside it (stacked at large text; "Tips will show
  again" once pressed). Unsearched, guides are grouped under small-caps area labels (Writing,
  Organising, Finding, Tasks and days, Capturing, Collections and manuscripts, Keeping notes safe,
  Making it yours); searched, best match first with the area over each title. A guide is a raised
  card: its title in Title 3, a one-line summary in `inkSoft`, a chevron; tapped, it opens to
  numbered steps (the figure in `inkSoft`, the step in ink) and its Try it as a secondary button
  ("Open Customise", "Start a note") that goes where the feature is. Nothing found: the magnifier
  engraving, "No guide for “…”", a caption, and Show every guide. Guides are data
  (`HelpGuides.kt`); `HelpGuidesTest` fails when a guide names a card or menu item the app doesn't show.
- **First-time hints** (`FirstTimeHint`, core/designsystem): a gilt `RhyNotice` with the lightbulb
  and one or two sentences, a × ("Dismiss tip") and no other action. Drawn inline in the page,
  never over content: on the notes list after the first two cards (what swipes do, in words that
  follow Settings → Customise), under the search field (operators), under Tasks' quick add (tasks
  in notes), at the top of a manuscript's binder (drag to reorder), above a collection's items
  (views and the ⋮ menu), and in Help (how to search). Each shows until dismissed, folds away, and
  is remembered; Help → Show tips again brings them all back.
- **Empty states that teach:** `MessageState` takes a `tip`, drawn as a `RhyTip`: a slip of gilt's
  wash (60% light, 45% dark) with a 2 dp gilt rule down its left edge, the lightbulb in gilt and one
  sentence in ink caption italic (4.5:1 on the slip). Every screen that can be empty has one: the
  blank page (with Try a sample note, a short note that shows a heading, a list, tasks with a date,
  a link and a tag), an empty folder ("No notes in this folder yet", how notes get in), no search
  results, Tasks, Trash (in words that follow the swipes), Activity, Attachments, Statistics before
  any words, a collection without items, a manuscript without chapters, the research pane, the Web
  without links, and the wide screen with no note open.

### Lists, sharing and two notes at once (section 4, branch `lists`)

- **Sort and View:** above the notes one row says how they are arranged in words: "Sort  Last
  edited ⌄" at the left and "View  List ⌄" at the right (stacked at the largest text), ink and
  `inkSoft`, never the accent; each opens a `RhyMenuItem` menu with the current choice checked.
  Sorts: Last edited, Date created, Title, Word count (longest first), and Manuscript order only in a
  manuscript's folders. Views: List (the full cards), Compact (one line a note in titleSmall, a gilt
  pin glyph when pinned, the folder in All notes and "5m ago" in small caps, a hairline rule under
  each, 48 dp rows) and Cards (a grid, two across on a phone, one more each 170 dp, of raised paper
  tiles: the cover picture, or the note's first picture, at 4:3 across the top, Lamplight dimming
  it as everywhere, then the title in titleSmall, up to five lines of the opening words when there is
  no picture, and when in small caps; the pin ribbon and the selection ring as on cards). Each
  folder, tag and All notes keeps its own.
- **Share…:** a top button of a note's More options: a sheet "Share the note" (headlineSmall) with
  five 56 dp rows, each a glyph, its name in titleMedium and what it gives in caption `inkSoft`:
  Text (the words, for a message), Markdown file, PDF (A4 pages in Literata on Paper, as printed),
  Picture (the note as one image, 1080 px wide, in the theme it is read in; a long note ends with
  "… the rest is in Rhylotic" in italic after about five screens), and Print or save as PDF last
  (Android's print dialog: a printer, or Save as PDF to keep the pages). Lists keep one tab stop for
  the words whatever the mark (•, ☐, ☑, 1.), marks in the accent.
- **Open beside… (split view):** in a note's More options → Note: the quick switcher, prompting "Open beside: a
  note's title" (the open note left out); the two notes then share the window, each a whole note
  page with its own bars: side by side with a hairline gutter at 600 dp and wider, one above the
  other on an upright phone (the upper one stops at the gutter, the lower one has no status-bar
  inset). Back closes the half last opened, leaving the other note open on its own.
- **Folder picker (every Move):** a sheet, not a dropdown, so it works with hundreds of folders:
  the question as a headline ("Move 2 notes to", "Move “Seed list” to", "Move the folder “Letters”
  into"), a "Find a folder" field with a search glyph that narrows the list as letters are typed
  (fuzzy, as the quick switcher: "dra" finds Projects / Drafts), then 48 dp rows of a glyph and the
  whole path in the reading face (wrapping, never cut; a note's glyph for No folder), the folder a
  note is in now in the accent with "Here now" in small caps. Typing a name that isn't a folder adds
  "New folder “…”" (the chosen notes go straight in). Used by the chosen notes' Move, a home or
  place card's Move to folder…, a swipe set to Move, and a folder chip's Move to folder… (the
  folders it can go into by path, never itself or one inside it, Top level first when it isn't there).
- **Pin and Favourite:** both offered wherever either is (a card's menu, the chosen notes' More),
  each saying what it does in a caption line under its name: Pin "Keeps it at the top of its folder
  and on the home", Favourite "Gathers it in Favourites, across folders" (plural when several are
  chosen). The home's empty Pinned tip and the empty Favourites say the same.
- **Renaming a chapter:** a quill (inkSoft, 20 dp in a 48 dp target) at the end of each chapter
  heading in the binder; it swaps the heading for a raised slip in place: RENAME CHAPTER in small
  caps, a CHAPTER field, Cancel in ink and Rename in the accent.

### Depth (section 4b)
- **Icons and colours:** a note or folder can wear one of 30 Rhylotic Line icons and one of nine
  curated colours (Oxblood, Rust, Gold, Sage, Teal, Sky, Plum, Rose, Slate). A colour is a hue; its
  shade in each theme is worked out (`NoteTint.shade`: darkened on light themes, lightened on dark
  ones) just far enough to reach 3:1 on page, raised and canvas, so it is a mark, never text; a wash
  of it (15% on light, 24% on dark, over raised) keeps ink text at 4.5:1 (`NoteTintContrastTest`, on
  every palette). The mark (`LookMark`) is the icon in its colour (ink-soft with no colour), or a
  dot of the colour with no icon; on a note card it stands before the title (20 dp), on a folder chip
  it replaces the portfolio glyph. Chosen in a slip under the editor's bar (note) or a sheet (folder
  chip's long press): ICON AND COLOUR in small caps, a 44 dp preview well with the choice in words,
  then ICON and COLOUR grids of 48 dp targets, the chosen one on an accent wash ringed in ink.
  Notes keep `icon:` and `color:` in their front matter; folders in their own record.
- **Status labels:** `status:` in the front matter: Idea (gold), Draft (sky), Revising (plum), Done
  (sage), or any word of the writer's own (its colour picked from its letters). Shown as a pill:
  small caps in ink on the colour's wash, a 6 dp dot of the colour first, in the card's colophon after
  the star and before the date, and on manuscript index cards. The slip offers the labels as chips
  (each with its dot), one's own label in a field, Clear status. Notes → More → Filter by status…
  lists them with counts and searches `status:`.
- **Favourites:** a gilt star (14 dp) leads a starred note's colophon.
- **Archive:** archived notes leave every list, the home and search (search finds them with
  `is:archived`); Archive is a place on the home and in Notes → More → Places…. Archiving offers Undo in an ink-slip snackbar.
- **Notes → More → Places…:** a sheet (PLACES headline, one caption on what places are, then the
  home's places card: Favourites, Archive, each smart folder, New smart folder), so the places are a
  tap away when the home is hidden or its Places folded. The quick switcher has them as commands
  too (`>` Favourites, Archive, "Smart folder: …", New smart folder).
- **Home and place cards' hold:** a menu with an icon on every row: Open, Pin/Unpin and Add to /
  Remove from favourites (each explained), Move to folder… (the folder picker), Archive or
  Unarchive, Move to trash (danger). The same actions the list's selection offers for one note; a
  menu rather than choosing, since the home and places gather notes from every folder. A pinned
  note wears the gilt ribbon here too.
- **Places (Favourites, Archive, a smart folder):** a top bar with the name and a back arrow, one
  caption under it saying what the place is (a smart folder its rule in words: "Notes that match:
  #novel · Draft or Revising · edited in the last 7 days"), then raised cards (the mark, title, two
  lines of preview, a colophon of star, status, when, folder). Empty, each teaches with an engraving
  and one sentence on how notes get there.
- **Smart folder editor:** a full screen (not a dialog): Cancel (×) and a filled Save in the top bar,
  then NAME, WORDS, TAGS and STATUS as chips, EDITED (Any time, Today, Last 7 days, Last 30 days,
  Between… with From and Before fields), Only favourites (a switch row), ICON AND COLOUR (the same
  chooser), and at the foot "Finds 3 notes now", counted as it is set.
- **The home:** above the notes at the library's top (under the folder chips). Sections, each with
  a 48 dp head of its name in small caps, a quiet hint (today's date, the pinned count) and a faint
  chevron: tap folds or opens it; hold offers Move up / Move down (TalkBack actions too); both kept
  on the phone. TODAY: a raised card for today's note (calendar glyph, "Today's note", its first
  words or "Not started. Tap to begin."), the writing so far as one 48 dp line (a chart
  glyph, "412 words today · 6-day streak · 2,318 this week" in lining tabular figures, each figure
  held to its words by no-break spaces so a narrow line breaks only at a dot, a chevron; with
  nothing written, how a streak starts) that opens Statistics, and a card of tasks due today and
  overdue (overdue in danger), at most four, each led by a real tick: a 48 dp checkbox target (the
  checkbox glyph, 22 dp) that ticks the task off through Tasks (Undo on the ink slip), the rest of the
  row opening its note (All tasks only when more are due than the four shown: Tasks is in the dock).
  A section with nothing to show isn't drawn (no tasks card when nothing is due, no PINNED without a
  pin from a folder): a note just written must be on the first screen when its writer comes back, and
  Help does the teaching. PINNED
  (four, from folders: an unfiled pinned note leads the list just below, so it is never shown twice)
  and RECENTLY EDITED (three): compact cards (no preview). PLACES: one raised card of 52 dp rows
  (Favourites and Archive with counts, each smart folder with its mark, New smart folder in ink-soft)
  and, with no smart folders, a caption saying what one is. RECENTLY EDITED and PLACES start folded,
  so on a phone the first note is on the first screen; once the person folds or opens any section,
  their choice is kept. Folded sections next to each other share one shelf row, each its name in
  small capitals and a chevron down (a 48 dp target; hold for Move up / Move down), wrapping at large
  text. After the home, NOTES in the same small capitals leads the Sort and View row, whose picks then
  show only their glyph and choice ("≡ Last edited ⌄", "☰ List ⌄"; TalkBack still hears Sort and
  View); when the three don't fit whole, NOTES takes its own line above them, so "Last edited" is
  never cut (alone, with "Not in a folder", when the top holds no notes), and marks where the
  list starts; tapping it brings the notes to the top.
- **The library's top, empty:** with every note in a folder, one line in ink-soft: "Notes not in a
  folder appear here. Your 12 notes are in the folders above." Inside a folder, "No notes in this
  folder yet" and how notes get in. With no notes at all, nothing (the blank page, or the folders).
- **One note's appearance:** More options → Look → Appearance… (a slip): FONT (As the app, Serif,
  Sans, Mono, each chip set in its face), SIZE (two 48 dp "A" steps around the percentage, 85–140%),
  PAGE WIDTH (Narrow, Normal, Wide; Narrow takes the page to 84% of a phone's width, Wide shows on
  wider screens), LINE SPACING (Tight 0.88×, Normal, Airy 1.18× the reading line height) and PAPER
  (None, Laid, Cotton: §4). Each choice shows on the note at once; Done keeps `font:`, `font-size:`,
  `width:`, `line-height:` and `paper:` in its front matter (Normal and None leave no key). Write and
  Read both draw from it (`NoteAppearanceScope`).
- **Named snapshots:** More options → History → Keep a snapshot… (a slip with a name field) and, in
  Version history, "Keep a snapshot…" under the caption and "Name this version…" in a version's compare view.
  A named version leads its row with a small gilt flag and its name in medium weight, the date and
  "kept for good" in small caps under it; named versions are never pruned.

### Writing depth (section 4b)
- **Look up (dictionary and thesaurus):** the selection menu's Look up opens a sheet (the note, its
  caret and Undo stay under it): LOOK UP in small caps, the word as the dictionary has it in the
  display cut ("goose" for "geese", with "From “geese”." in caption italics under it), and while it
  can replace the selection "Tap a synonym to put it in place of “Happy”." Then each part of speech
  under an overline with its count (ADJECTIVE · 4 SENSES), most used part first; each sense numbered
  in small tabular figures, its definition in the reading face at 16 sp (capitalised, a full stop),
  its example in caption italics in curly quotes, its synonyms as raised action chips that wrap, and
  OPPOSITE in small caps before its antonyms' chips. Five senses show, then "Show all 41" (ink text
  button). A chip puts its word in place of the selected one, capitalised as that word was ("Glad"
  for "Happy"), the punctuation and a possessive's 's left as they were: one Undo step; TalkBack
  says "Use “glad”" and offers Look up glad. "See also" chips (a form that is a word too: "running"
  and "run") and Nearby chips (a word not found) look that word up in the sheet, a back arrow beside
  LOOK UP walking back. WordNet's credit closes it in 13 sp caption `inkSoft`. Looked up off the main
  thread ("Looking up “quiet”…" meanwhile) in WordNet 3.0, shipped as a 3.7 MB block-compressed
  asset (`tools/dictionary/build_wordnet.py`), its licence in `assets/licenses`.

- **Writing tools (readability and most used words):** More options → Note → Writing tools, or
  Note info's "Readability and most used words" (ink text button under Length), opens a sheet set as
  Note info is: "Writing tools" in Title 2, the note's title in caption italics. READABILITY: the
  Flesch reading ease (0–100, clamped) in Display figures with its plain name beside it in Title 3
  ("Plain English", "Fairly difficult": Flesch's own bands) over "Flesch reading ease, out of 100" in
  caption; a forest hairline scale with a dot where the note sits, HARD and EASY under its ends;
  one caption saying higher is easier and the Flesch–Kincaid grade in words ("the level of a
  9th-grade reader"); then facts as a colophon: Sentences, Average sentence, Average word (letters ·
  syllables), Longest sentence. LONG SENTENCES · N: a body line ("2 sentences run over 25 words."),
  OVER in small caps, chips for 20, 25, 30 and 40 (tabular) and WORDS after them (the line kept while the app runs), and
  "Highlight long sentences" (ink). MOST USED WORDS: a caption, then rows (48 dp) of the word in the
  reading face with "12 times" in small caps at the end over a 3 dp forest share line, twelve then
  "Show more" (to 40). Only prose counts (front matter, code, maths, tables, headings, link addresses,
  tags and marks are left out; each list item and paragraph ends a sentence). Worked out off the main
  thread ("Reading the note…" meanwhile). A word's row closes the sheet and opens find on it (Whole
  words). Highlight closes it, switches to Write if need be, and marks the long sentences with find's
  wash (the current one stronger), under a slip in find's place: LONG SENTENCES in small caps over
  "1 of 3, over 25 words" (tabular), Previous and Next (chevrons) and Stop highlighting (×); Back
  closes it, as opening find does. The marks move with each edit and are found again when typing
  pauses (600 ms), off the main thread.

- **Writing sessions:** More options → Focus → Writing session… ("End writing session" while one
  runs in this note) opens a slip under the bar, as the word goal's: WRITING SESSION in small caps, a
  caption ("A timer, a word target, or both. It keeps time if you leave the app."), TIMER and WORD
  TARGET in small caps over rows of chips (None, 15/25/45/60 min, Other; None, 250, 500, 1,000,
  2,000, Other), Other opening a `RhyTextField` for the number; Cancel in ink and Start session in the
  accent, wrapping at large text; the slip scrolls within 72% of the window. 25 minutes and no target
  to begin with. While it runs, a chip in the header's row: a forest ring of how far along it is
  (by time, or by words without a timer) and the time left ("13 min"; the time so far without a
  timer, "180/500" with only a target), Pause (or Resume) as the chip's other half. The chip opens
  the session's slip: WRITING SESSION, a 3 dp `forest` hairline on a faint track, a `DotLine` in
  small-caps tabular figures ("Session · 13 min left · 180 of 500 words"; "Session paused" when
  paused), then Pause (Resume), End session and Close. The clock moves every 5 s (each second in
  the last minute); the words are the count taken when typing
  pauses, so typing never waits on it. When the timer runs out (or, with no timer, the target is met)
  a slip in the same place: SESSION DONE, "312 words in 25 min" in Title 2, a `DotLine` of the pace
  ("12 words a minute"), the target and the timer, one gentle caption sentence, then Another session
  (ink) and Done (accent); a goal met gives a confirm haptic, nothing louder. The session is kept on
  the phone as it changes (its time the wall clock's), so it outlives leaving the app and the app
  being killed; one whose timer ran out while away ends, capped at its timer, when its note opens.
  Statistics gains WRITING SESSIONS after the chart: this week's count, time and words as an ink
  `DotLine`, the best pace in caption, then the last five, each its note's title in body over a
  small-caps `DotLine` (Today 09:30 · 25 min · 312 words · 12 a minute · Goal met); before any, a
  caption saying where sessions start.

## 7. Motion

Springs everywhere; durations only for fades.

| Token | Damping | Stiffness | Use |
|---|---|---|---|
| `Spring.snappy` | 0.86 | 700 | Presses, toggles, chips |
| `Spring.settle` | 0.82 | 380 | Cards, sheets, layout changes |
| `Spring.gentle` | 0.9 | 180 | Large moves, shared elements |
| `Spring.lively` | 0.6 | 500 | Delight: ink tick, pin ribbon, plant sway |

- **Fades:** 160 ms in, 120 ms out, `FastOutSlowIn`.
- **Staggered entrances:** list items rise 12 dp and fade in, 22 ms apart, capped at 10 items.
- **Shared elements:** note card → editor (title and card surface morph),
  Web node → its note. Run on `Spring.gentle`.
- **Web camera flight:** picking a note (the list, Go in its field, Centre) flies the chart there in
  450 ms, `FastOutSlowIn`: the point under the target glides straight while the zoom eases
  geometrically, rising (zooming out) midway on a far flight. Reduced motion jumps. A touch stops it.
- **Web lonely notes:** a "Lonely notes · N" chip shows the notes with no links as small dim stars
  (the loose-notes hue) on a dashed orbit just outside the chart's box, newest at the top; showing
  it flies out to take the ring in. They are named once zoomed in (~1.7× the fit); one selected says
  "Not linked yet" and offers "Link from…" (opens it). Opened from a lonely note, the ring is up.
  No other name covers the selected star.
- **Web preview:** long-press a star for a lifted card beside it (above when there is room): links
  count, name, first lines in Read's serif at 15/23. Lifting or dragging past the touch slop puts it
  away; the selection doesn't change. The list's rows carry a "Preview" accessibility action.
- **Predictive back:** enabled app-wide; screens scale to 0.94 and round their corners as the
  back gesture progresses.
- **Haptics:** `TextHandleMove`-light on ticks and chip selection; `LongPress` on drag start and a Web preview;
  `Confirm` on save of a goal reached; never on scroll.
- **Reduced motion:** when animator scale is 0, springs snap, staggers and ambient drift stop.

---

## 8. Layout

- Spacing scale (dp): 2, 4, 8, 12, 16, 20, 24, 32, 40, 56, 72.
- Gutters: 20 dp phones, 32 dp from 600 dp, reading column centred and capped at 66 characters.
- Corner radii: 8 (small), 14 (controls), 18 (cards), 28 (sheets).
- Wide screens: list column 340–400 dp beside the reading column; never stretch text.

---

## 9. Review rubric (SCREEN_REVIEW.md)

Each screen is scored 1–10 on: hierarchy, rhythm and spacing, alignment, contrast and legibility,
materials and depth, delight, consistency with the rest of the app, robustness (large text,
tablet, empty and error states). A screen ships at **9 or above**: no stock components, no clipped
text, no floating buttons covering content.
