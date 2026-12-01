# GATE responsive UI handoff

## Goals

- Preserve all operational functions and domain models.
- Keep every primary control at least 48 dp high.
- Reflow cards instead of shrinking labels and values.
- Do not use horizontal scrolling for core information.
- On narrow devices use 1–2 columns; on tablets and wider screens use 3–4 columns.
- Every status remains text-and-icon plus color.

## Breakpoints

- `< 380 dp`: compact one-column layout
- `380–599 dp`: two-column metric/grid layout
- `600–839 dp`: three-column layout
- `>= 840 dp`: four-column layout

## Handoff

The reusable `GateResponsiveLayout.kt` helpers in this commit provide `GateLayoutBreakpoints`, `GateAdaptiveColumns`, and `GateControlRow` for applying the grid to existing GATE tabs without replacing their data or business logic.
