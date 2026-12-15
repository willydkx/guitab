# guitab: design system

**Direction:** a setlist taped to the stage floor. The screen is a sheet a musician reads mid-song from a metre or two away, with the chord that is sounding now written large in marker. Chosen on 9 Dec 2026 on the decision page ("Setlist pegado al escenario").

## Colour

| Token | Hex | Use |
|---|---|---|
| `--floor` | #141311 | Shell. The black stage floor |
| `--floor2` / `--floor3` | #1c1b18 / #262420 | Transport bar, controls, timeline track |
| `--rule` | #33312c | Dividers on the floor |
| `--paper` | #f6f4ee | Everything you read while you play: the now sheet, the songbook, tablature, the setlist, the editor |
| `--ink` | #151412 | Chord names (black marker) |
| `--ink2` / `--pencil` | #5d5a53 / #8b877d | Secondary text on paper; N.C. and bar numbers |
| `--tape` | #b9bcbf | Gaffer tape on sheets; the toast |
| `--hl` | #ffd23f | Highlighter. Use it **only** for "you are here" (current beat, playhead, fingers) and for play/search |
| `--red` | #e0402e | Red marker. Chord root and your corrections |

The timeline is the only place with one hue per chord (hsl at 34% saturation, 38% lightness), so you can spot sections at a glance.

## Type

- **Marker:** Permanent Marker was the original hand-lettered face. Since 13 Dec 2026 it is gone: `--marker` points to Archivo Black, and the logo and icon use it too.
  - It does not tell `m` from `M`, so the chord quality (m, 7, m7) is always set in `.q`, the sans at 800 weight and 0.62em. In SVG this is a `tspan`. Use `labH()` / `labS()` for this, never `label()`, whenever the text is rendered in marker.
- **UI:** Segoe UI Variable / Segoe UI. Used for controls, settings and body text. Numbers use tabular figures.
- **Tablature:** Consolas for the tab digits.

## Components

- **`.sheet-paper.taped`:** a white sheet with a shadow, held by two strips of tape (::before and ::after). The now sheet is tilted −1.2°; the setlist +1°; the loading sheet −1°.
- **Now sheet:**
  - "Ahora" label, chord at 156px (118px in tab mode, next to the paper diagram).
  - Beat dots in ink.
  - "Luego" with the next chord and "en N tiempos".
- **Songbook:** one paper sheet with bars. The current half-beat gets the highlighter with no transition: it jumps on the beat. Corrections are shown in red, underlined.
- **Source chip:** next to key and tempo, says where the chords come from: "Acordes de Ultimate Guitar" with a small green dot when the sheet guides the analysis, or "Sin partitura en internet" / "no encaja" in muted grey. Clicking it opens the original. Not yellow: yellow stays for "you are here".
- **Tablaturas (`#orig`):** the internet sheets on their own paper sheet, under a "Compases / Tablaturas" switch in the songbook. A bar on the paper picks source (Ultimate Guitar; Songsterr is an outbound link with a drawn external icon), type (ink-outlined buttons with a count; the chosen one filled in ink) and version (a native select, most voted first). While playing, the chord that sounds gets the same yellow highlighter as the songbook (no transition) and the sheet scrolls to keep it about a third down; chords are clickable to seek. "Acordes: Como suenan / Como en la hoja" appears when the sheet is written with capo; tabs without chords get "Bajar sola: No / Lenta / Media / Rápida".
- **Internet stage view (`#ugStage`):** third option of the Mástil / Tablatura switch. A paper strip in place of the fretboard: the whole tab in one horizontal line (monospace, 19px; 15px on phone), section names in marker above their first bar, the current bar tinted, and a yellow highlighter bar moving through it; the strip keeps the cursor about 30% from the left. Above it, type and version pickers and the nudge buttons (−1 compás, −1 tiempo, +1 tiempo, +1 compás). Section names in marker; chords and lyrics in a monospace face so the chords stay over their syllable (alignment is the data here); a meta line with capo, rating and a link to the source.
- **Fretboard:** dark wood, fingers in highlighter yellow, root in red with its note name, next chord outlined in a yellow dashed line.

## Motion

- **Chord change:** clip-path wipes from left to right in 120ms with `--ease-out` (cubic-bezier(.23,1,.32,1)). This happens on the beat and reads as the chord being written.
- **Toast:** a strip of tape that rises 10px and fades over 220ms. It uses a transition, not keyframes.
- **Strings:** they vibrate when the chord changes.
- **Hover:** only behind `(hover:hover) and (pointer:fine)`.
- **Reduced motion** (`prefers-reduced-motion`): removes the writing animation, the string vibration and the toast movement, and keeps the fade.

## Phone (portrait, up to 640px)

The same world, rearranged for a phone on a music stand: nothing scales down, the layout changes.
- **Fixed at the top:** the "now" sheet split in two: the current chord in marker on the left (84 to 112px), "Luego" with the next chord in its own column on the right. Under it, the fretboard.
- **Fretboard:** on a narrow screen it only draws the frets the chord needs (5 at least), in a less wide drawing, so the fingers are about twice as big.
- **Middle:** the songbook scrolls, with the settings at the end. Following the playing bar works on whatever is scrolling.
- **Bottom, in thumb reach:** play (58px, yellow) beside the timeline, with the speed under it. The volume slider is hidden: the phone has buttons.
- **Touch:** controls are at least 40px tall. Tap a bar to jump, long-press to correct; the chord editor opens as a sheet along the bottom. The songbook hint is shown once as a toast instead of taking space.
- **Chips:** only the values ("B menor", "74 bpm").

## Logo

"Letras en las cuerdas", chosen on 9 December 2026. The letters g-u-i-t-a-b each sit on one string of a six-line tab staff and rise from the 6th string to the 1st, like an arpeggio. Each letter has a block of the background colour behind it, the way a fret number sits on a tab line.

- **Header (13 Dec 2026, chosen on a page with five options):** the "g" in a red `--spot` square, like the catalogue section letters (S, R), with "guitab" next to it, both in Archivo Black (22px and 26px; 18px and 21px on phone). It is HTML, not SVG. The earlier versions, with letters climbing the strings, looked odd at header size, at any size or spacing. Intro: the square scales in from .9, then the word slides 6px in (320ms, `--ease-out`). `tools/logo.py` `cabecera()` keeps the old staircase for reference only.
- **Icon:** a sheet with the "g" on the 6th string. Since 13 Dec 2026 its colours are inverted to match the black header: a #151412 sheet with grey lines and a #f6f4ee "g". The "g" is Archivo Black, like the header, and every ICO size (16 to 256) is rendered on its own instead of being scaled down. The files are `guitab.ico` and `assets/guitab-icono.png`. The mocks are in `.impeccable/mocks/logo/`.

## Menus and settings (12 Dec 2026)

- **Header menu:** Setlist, Configuración and Atajos next to the logo (icons only under 980px; Atajos hidden on phone). The open one gets a strip of gaffer tape behind it, tilted −1.5°. On the song screen, a "Canción" dropdown sits next to "Buscar otra canción": copy chords or tab, remove corrections, open the internet sheet, what shows on top (Mástil / Tablatura / Internet), settings and new song. On phone the dropdown opens as a sheet along the bottom.
- **Drawers:** paper sheets with one strip of tape that slide in from the edge (Setlist from the left, Configuración from the right) over a dark scrim. On paper, the chosen option of a segmented control is filled with ink, as in the Tablaturas bar.
- **Configuración** (global, saved in `prefs.ui`):
  - Pantalla: chord size (Normal 156px / Grande 186px / Enorme 218px), highlighter colour (yellow, green, pink, orange, blue: it replaces `--hl` everywhere, including the fretboard fingers), floor (black, wood planks, night blue: it swaps `--floor*` and `--rule`), animations (Todas / Pocas / Ninguna).
  - Sonido: metronome, count-in (none, 1 or 2 bars of clicks before the song starts, with the beat number in red marker over the now sheet), sync.
  - Lectura: instrument, notation.
  - Tus datos: how many analyses are stored; empty the setlist and delete stored analyses, both with a second press to confirm.
- **Per-song settings** stay in the side column, now called "Esta canción", with a link to Configuración.
- **Shortcuts sheet:** paper in the centre, `kbd` keys drawn as paper keys. Keys: Space, ←/→, ↑/↓, T, M (metronome), S (setlist), `,` (settings), `?`, Esc.
- **Stage light:** a soft radial light from the top of the window over the floor.

## Motion (12 Dec 2026)

- **Logo entrance**, once per launch: the red "g" square scales in, then the word slides in (see Logo). It replaced the letter arpeggio on 13 Dec 2026.
- **Screen entrance:** when the screen changes (home, loading, song), the pieces are placed on the floor one after another, 55ms apart: they rise 18px and fade in over 420ms; paper sheets also straighten from an extra −1.6°. Uses the `translate`/`rotate` properties so the sheets keep their own tilt.
- **Drawers:** `transform` over 420ms with `--ease-drawer` (cubic-bezier(.32,.72,0,1)); scrim fades in 300ms. Dropdown: scale .96 to 1 and fade, 180ms, from its top-right corner. Shortcuts sheet: scale .96 and fade, 200ms.
- **Keyboard-opened** drawers and sheets (S, `,`, `?`, Esc) open and close with no animation.
- **Beat dot:** the dot of the beat that sounds pops from 1.35 to 1 in 200ms.
- **Lists:** search results and the setlist drawer rows come in 30–35ms apart.
- **Buttons:** press to scale .97 in 120ms.
- **Levels:** "Pocas" (and `prefers-reduced-motion`) keeps only fades; no strings, pops or movement. "Ninguna" turns every animation and transition off.

## Saved songs and drawer exit (13 Dec 2026)
- "Guardadas" is the third header item (heart). A left drawer, "Tus guardadas", lists them with no limit, newest first, stored in `acordes:favs`. The heart next to the song title (red when saved), the F key or the "Canción" menu saves or removes the current song. Only songs opened through guitab (with a YouTube id) can be saved; a dropped local file shows no heart.
- Drawers close faster than they open: 300ms with `--ease-out`, against 420ms with `--ease-drawer` on open. They travel 48px past the edge so neither the shadow nor the rotated corner lingers. Picking a song from a drawer waits for the drawer to leave before loading, because the load blocks the main thread and froze the drawer half-way out.

## Home: convention catalogue on newsprint (13 Dec 2026)
Chosen on the decision page after three rounds ("Catálogo de feria en papel de periódico"). Only the home screen changes; loading and the song screen keep the taped-setlist world. Contract: `.impeccable/surfaces/index-html-home.md`.

| Token | Hex | Use |
|---|---|---|
| `--news` / `--news2` | #e4e1d8 / #d9d5ca | Newsprint ground (with a 4px dot screen); empty image cells |
| `--nink` / `--nink2` | #151515 / #4a4842 | The single ink: type, rules, cell borders, the black Guardadas column; secondary text |
| `--biro` | #1d4ed8 | Only saved songs: the hand-drawn circle around a cell, the G-codes, focus rings |
| `--spot` | #d22a16 | Only the section letter (S, R) and the "La última" tag |

- **Type:** Archivo Black (`--cat`) for the CATÁLOGO title, codes and buttons; Archivo Narrow (`--nar`) for everything else. Both embedded as base64 woff2 (assets/fonts), so the page stays offline.
- **Cells:** every song is a cell in an edge-to-edge grid (`repeat(auto-fill,minmax(132px,1fr))`, 3 columns on phones) with 1.5px black rules. Each cell holds a square cover, a code (S-01 setlist, R-01 search results, G-01 saved, numbered by CSS counters), a title (two lines max, YouTube suffixes like "(Official Video)" removed) and the artist. The last row is padded with hatched empty cells.
- **Covers print in the paper's ink:** grayscale, contrast 1.35, multiplied onto the newsprint. On hover the cover comes back in colour (filter transition 220ms). This is the screen's one signature move.
- **Saved songs** are circled in blue biro: an SVG path with a non-scaling stroke, rotated -2.5deg, over the cell.
- **Layout:** the band holds CATÁLOGO (88px; 64px under 980px; 50px under 640px) and the search, above a 4px black rule. Under it, the hall: the cell grid on the left and a 340px black column on the right with Guardadas and the file drop.

## Whole app in the catalogue world (13 Dec 2026)
At his request ("actualiza toda la interfaz"), the newsprint catalogue now covers every screen and replaces the dark stage with taped sheets. The override block "toda la app en el catálogo" at the end of the first `<style>` redefines the base tokens, so older rules inherit it.

- **Ground:** `--floor` is newsprint #e4e1d8 with the 4px dot screen. The header is solid ink, and the active menu item is a newsprint block (no tape, no tilt).
- **Sheets** (now chord, loading card, songbook, internet sheet, editor, dropdown, shortcuts): `--paper` #f7f6f1 with a 2px ink border. Tape, tilt and drop shadows are gone; floating layers (dropdown, editor, shortcuts) keep one soft shadow so they read as lifted.
- **Drawers:** full-height white sheets with a 4px ink edge, an uppercase Archivo Black title over a 3px rule, and numbered rows (01, 02…) with covers in grayscale that turn colour on hover, as on the home.
- **Type:** `--marker` now points to Archivo Black (chord names, section titles, song title in uppercase) and `--ui` to Archivo Narrow. The guitab logo also moved to Archivo Black on the same day.
- **Controls:** square corners everywhere. Selected state is ink fill with paper text. The play button is a black square, the playhead an ink bar with a highlighter halo.
- **Colour roles:** highlighter `--hl` (user-chosen) marks what is playing; red #d22a16 marks hand corrections and the root note; blue biro marks saved songs (the heart turns blue).
- **Paper setting** (formerly "Suelo"): Periódico (default), Kraft #d3c3a2, Gris azulado #d2d7dc. The stored values are still `negro`/`madera`/`noche`, so saved preferences keep working.

## Preview, colour cover and performance (13 Dec 2026)
- **Preview in search results:** each result has a black square button in the corner of its cover that plays 30 seconds without opening the song.
  - Apple results play their official `previewUrl`. For YouTube results, `/api/preview` downloads only the start of the audio (about 2 MB) and playback starts at about a third of the song, between 15 s and 75 s.
  - While a preview plays, the cover shows in colour, the button turns highlighter yellow with a stop icon, and a highlighter bar runs along the bottom of the cover.
  - Audio fades in over 220 ms and out over 160 ms.
  - Only one preview plays at a time. It stops on a new search, when a song opens, when leaving the home, when the window is hidden, or with Escape.
- **Song screen:** the cover is in colour at 56px with a 2px ink border. Titles drop YouTube suffixes; the full name is in the tooltip.
- **Performance rules:**
  - The per-frame `tick` writes only what changed. The playhead moves with `transform`, and the played overlay uses `scaleX`.
  - The fretboard is built from stacked layers: a static background SVG that is reused across chords, one strip SVG per string, and the fingers on top.
  - String vibration runs with WAAPI on each strip, so it is composited: no `getBBox` and no CSS animation on SVG children.
  - Measured in Chrome, paused: 351 → 19 ms/s of main-thread work. Playing: 505 → 127 ms/s, and layouts dropped from 151/s to 24/s.

## Song screen polish (15 Dec 2026)

- **Spacing:** 4px steps (16 / 24 / 32) on the stage, the transport and the side column.
- **Side column:** headings at 16px Archivo Black, the same step as the Configuración sections, so "Esta canción" shares its line with the Configuración button and "Acordes de la canción" fits on one.
- **Capo suggestion:** dashed ink outline with no fill. Yellow stays for what is sounding.
- **Fretboard fingers:** flat `--hl` (root in `--red`) with a 2px ink outline. No gradients, no shadows.
- **Speed:** one joined `.seg`, like every other selector. On phone it sits fully below the timeline.
- **Bar numbers:** 12px in `--ink2`.
