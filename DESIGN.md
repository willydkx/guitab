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

- **Marker:** Permanent Marker, embedded as base64 woff2 so it works offline. Used for chord names, headings and the logo.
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

- **Header:** a compact version, 54px tall (letters closer together and larger).
- **Icon:** a paper sheet with the "g" on the 6th string. The files are `guitab.ico` and `assets/guitab-icono.png`. The mocks are in `.impeccable/mocks/logo/`.
