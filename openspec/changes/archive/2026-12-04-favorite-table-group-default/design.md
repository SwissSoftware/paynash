# Design

## Context

- `_OrderScreenState` (`app/lib/orders/order_screen.dart`) keeps `_selectedGroupId` and `_favoriteGroupId`. `_loadFavorite()` sets both once in `initState`; afterwards only tab taps (`_selectGroup`) and `_setFavorite` change the selection. `_openPicker()` shows whatever was selected last, so the last tab survives closing the picker and sending.
- The chosen table is `DraftStore.currentKey` (upper-cased label or `null`); after a successful send it is `null`.
- `_dropHiddenGroup()` falls back to "All" when the selected group has no tab.
- Tabs only exist in the picker sheet, so "the selection while the picker is open" is the only place a selected group is visible.

## Goals / Non-Goals

**Goals:**
- One rule that decides the tab each time the picker opens, so the behavior does not depend on the screen's history.

**Non-Goals:**
- Changing how the favorite is stored (`TableGroupPrefs`, per user and device).
- Remembering a non-favorite tab across picker openings.

## Decisions

### D1. Compute the opening tab in `_openPicker()`
Before the sheet is shown, `_openPicker()` sets `_selectedGroupId = _openingGroup()`:
1. Chosen key matches an active table (`_tables`, by number) whose group differs from the favorite → that table's `groupId` (`null` = "All" for an ungrouped table).
2. Otherwise → `_favoriteGroupId` (`null` = "All" without favorite).
Then `_dropHiddenGroup()` applies, so a favorite or table group without tab falls back to "All".
Tab taps inside the open sheet still update `_selectedGroupId` as today; `_setFavorite` keeps selecting the new favorite.
- *Alternative:* reset `_selectedGroupId` to the favorite after sending and after closing the picker. Rejected: needs several reset points (send, close, table switch, parked tables) and still misses the chosen-table exception; one computation at opening covers all cases.

Because "Send without table opens the picker" also goes through `_openPicker()`, the rule applies there too (no table chosen → favorite).

### D2. Unknown typed labels open on the favorite
A typed label that matches no active table has no group and no chip in any tab; opening on the favorite is the most useful default (spec scenario "Typed label without a table").

### D3. Favorite not yet loaded
`_loadFavorite()` is async. If the picker opens before it finished, `_favoriteGroupId` is still `null` and the picker opens on "All"; `_loadFavorite()` keeps setting the selection when it completes, as today. Acceptable: the load is a local `SharedPreferences` read.

## Risks / Trade-offs

- [Waiter browses another row, closes the picker, reopens and must select it again] → Intended by the request; the favorite star is one tap away if the waiter changes section.
- [Existing tests encode "last tab stays"] → Update "the selected group stays after sending", "the selected group and the favorite stay when the picker is closed and reopened", and the narrow-field tests that expect the last tab after sending.
