# GATE — visual implementation specification

## Reference
Use the original DTA gate screenshots stored in `public/assets/aistudio/` as the visual source of truth. They show the real gate workflow, not a generic warehouse dashboard.

## Visual language to preserve
- Deep charcoal header with a yellow/black industrial safety accent.
- Light mint workspace canvas in the reference web interface.
- White operational cards with restrained borders and soft elevation.
- Green for completed/confirmed work; orange for attention and warnings.
- Dense but legible data tables for stock and pallet registers.
- Large, distinct operation cards for export and import devanning.
- A true time-grid for ramp/slot scheduling; do not flatten it into a generic list.
- Shipment dossiers must visually separate Booking, File/HBL, shipper/consignee, weight, seals, ADR, CIR and photo evidence.

## Mobile adaptation
- Keep the same information hierarchy, but reflow to one column.
- Navigation targets must be at least 48 dp high; labels must remain readable without clipping.
- Keep the current section title and its purpose visible after navigation.
- Put the primary operational action in a stable, predictable location.
- Use horizontal scrolling only for navigation/filter rails; never make core information depend on horizontal scrolling.
- Tables may become stacked records on narrow screens, but preserve field labels and values.
- No overlapping cards, clipped controls, or nested scrolling traps.

## GATE information architecture
1. Pulpit — operational KPIs, alerts, ramp occupancy and shortcuts.
2. Eksport CFS — receipt, Booking/File/HBL, documentation, seals, ADR/CIR and pallet evidence.
3. Rozformowania importowe — arrival, ramp queue, unload, scanned units and stock intake.
4. Stany magazynowe — real stock with availability, allocation, loaded and blocked states.
5. Załadunki / wydania — dispatch, driver, ramp, slot, scan progress and close-out.
6. Harmonogram — hourly ramp/slot grid with conflicts and completed operations.
7. Kierowcy — check-in, yard presence, ramp and check-out.
8. Zespół / log — permissions and immutable operational history.

## Status semantics
- Grey: planned.
- Red: arrived and waiting for a ramp.
- Amber: ramp allocated, physical placement not confirmed.
- Cyan: physically confirmed at ramp, ready to start.
- Blue: operation in progress.
- Green: completed.

Status color must always be accompanied by a text label and next-action cue; never rely on color alone.

## Current implementation note
The Android GATE shell now has stronger industrial navigation contrast, larger tap targets, a persistent section heading and contextual subtitle. This is a safe visual-shell improvement; it does not claim that the full light-mint/white-card reference redesign or the previously discussed GATE state-machine changes are complete.

## AI Studio handoff
Apply this specification to the current AI Studio source project, preserving its newer functions and data model. Compare source files before importing changes from GitHub; do not overwrite newer AI Studio implementation wholesale.
