# GATE responsive UI handoff

## Goals

- Preserve all operational functions, domain models, audit events and Firestore synchronization.
- Keep primary controls at least 48 dp high.
- Reflow cards instead of shrinking labels and values.
- Do not use horizontal scrolling for primary navigation, filters, ramp occupancy or core information.
- On narrow devices use 2-column metric and filter grids; on wider screens use 3–4 metric columns.
- Every status remains text-and-icon plus color.
- Keep the operator's current section visible and clearly named after navigation.

## Breakpoints

- `< 380 dp`: compact one-column content; two navigation columns only below 320 dp.
- `320–839 dp`: three-column primary navigation (two rows for six destinations).
- `>= 840 dp`: six primary navigation destinations in one row.
- Header operational KPI strip: 3 columns on phones; 6 columns at 840 dp and above.
- Dashboard KPI cards: 2 columns below 560 dp; 4 columns at 560 dp and above.
- Driver filters and ramp forecast: 2 columns on phones; 4 columns on wider displays.

## Navigation and page hierarchy

1. Cloud/account state and operator actions stay in the header.
2. Current warehouse KPIs and operation feedback stay above the active workspace.
3. All six GATE destinations remain directly visible; selecting one changes the workspace without opening a horizontal tab strip.
4. The active section title and its short purpose remain visible above the content.
5. The workspace itself scrolls vertically; primary navigation and core filters do not require sideways gestures.

## Operational rules

- A driver in `BLOCKED` state remains physically on site until an explicit checkout is recorded.
- The on-site driver filter includes `CHECKED_IN`, `AT_RAMP` and `BLOCKED`.
- License plate comparison ignores whitespace and hyphens, so formatting differences cannot create duplicate active visits.
- A blocked vehicle can be checked out; it may be checked in again only after that checkout is recorded.

## Implementation

- `GateScreen.kt`: responsive primary navigation grid and adaptive operational KPI strip.
- `GateDashboardTab.kt`: adaptive 2×2 / 1×4 operation KPI cards.
- `GateDriversTab.kt`: wrapped filters and ramp-occupancy cards.
- `GateResponsiveLayout.kt`: shared breakpoints for navigation, header metrics, dashboard metrics and driver grids.
- `GateModels.kt` and `GateStore.kt`: shared on-site and normalized-plate rules.
- `GateStoreTest.kt`: duplicate-plate formatting, blocked-on-site and post-checkout re-entry tests.
