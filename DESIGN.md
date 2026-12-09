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
- **Fretboard:** dark wood, fingers in highlighter yellow, root in red with its note name, next chord outlined in a yellow dashed line.

## Motion

- **Chord change:** clip-path wipes from left to right in 120ms with `--ease-out` (cubic-bezier(.23,1,.32,1)). This happens on the beat and reads as the chord being written.
- **Toast:** a strip of tape that rises 10px and fades over 220ms. It uses a transition, not keyframes.
- **Strings:** they vibrate when the chord changes.
- **Hover:** only behind `(hover:hover) and (pointer:fine)`.
- **Reduced motion** (`prefers-reduced-motion`): removes the writing animation, the string vibration and the toast movement, and keeps the fade.

## Logo

"Letras en las cuerdas", chosen on 9 December 2026. The letters g-u-i-t-a-b each sit on one string of a six-line tab staff and rise from the 6th string to the 1st, like an arpeggio. Each letter has a block of the background colour behind it, the way a fret number sits on a tab line.

- **Header:** a compact version, 54px tall (letters closer together and larger).
- **Icon:** a paper sheet with the "g" on the 6th string. The files are `guitab.ico` and `assets/guitab-icono.png`. The mocks are in `.impeccable/mocks/logo/`.
