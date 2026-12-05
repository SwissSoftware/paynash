# Design

## Context

- `OrderScreen` (`app/lib/orders/order_screen.dart`) holds the whole draft in its own `State`: `_lines`, the table `TextEditingController`, `_customer`, and the idempotency key `_sendKey`. `HomeShell` builds only the selected section (`sections[index].build()`), so switching sections disposes `OrderScreen` and the draft is lost.
- Changing the table only rewrites the table controller; the lines stay, i.e. they silently "move" to the new table.
- Phone layout (< 720 px): `_DraftPanel` sits under the menu, the lines take up to 30 % of the height.
- `MenuBrowser` / `MenuTile` (`app/lib/menu/menu_browser.dart`) use one `GridView` with a fixed aspect ratio (0.8) for every tile; items without image show `ItemPlaceholder` (grey, same icon for all). `MenuBrowser` is shared by `OrderScreen` and `MenuScreen`.
- `HomeShell` is replaced by `main.dart` when the session leaves `loggedIn`, so state owned by `_HomeShellState` lives exactly as long as one login.
- No dark theme is configured; the app uses the default light Material 3 theme.

## Goals / Non-Goals

**Goals:**
- Drafts survive section switches and table switches for the login session, without backend changes.
- Keep the idempotency guarantee per draft (a retried send of an unchanged draft cannot create a second order).
- More visible products on phones; compact, distinguishable tiles for image-less items.

**Non-Goals:**
- Persisting drafts across app restarts or sharing them between devices or users (decided: memory only).
- Changing the wide (tablet/desktop) order layout beyond the open-order markers and the table-switch question.
- Changing the station order screen.
- Admin-configurable tile colours.

## Decisions

### D1. A `DraftStore` owned by `HomeShell`
A new `ChangeNotifier` (`app/lib/orders/draft_store.dart`) holds `Map<String?, OrderDraft>` keyed by the upper-cased table label (`null` = no table yet / tables off) plus the currently chosen key. `OrderDraft` carries `lines`, `customer`, and `sendKey`. `_HomeShellState` creates it once and passes it to `OrderScreen`; it is discarded with `HomeShell` on logout, and naturally on app close.
- *Alternative:* keep `OrderScreen` alive with an `IndexedStack` in `HomeShell`. Rejected: it keeps all sections alive (polling of hidden screens, memory), and does not solve parking per table.
- *Alternative:* a global singleton. Rejected: would survive logout and leak drafts to the next user.

`OrderScreen` keeps a table `TextEditingController` only for the picker's entry field; the chosen table comes from the store. Empty drafts are removed from the map so the "open order" marker means "has lines".

### D2. Table switch flow
`_pickTable` / typed-label confirm call `_switchTo(label)`:
1. Same table → close picker, nothing else.
2. Current draft has no lines → choose target (no question). If the current key is `null` with lines (products first), merge them into the target without a question.
3. Otherwise show a dialog with "Take along to table X", "Leave at table Y", and dismiss = cancel. Take along appends the lines to the target draft as separate lines (no quantity merging, so notes and counts stay exactly as entered) and moves the customer if the target has none; the source draft is removed. Leave just switches the chosen key.
Every change to a draft clears that draft's `sendKey` (existing rule in `_edit`).
The picker's entry field is no longer bound live to the chosen table: typing does not switch until confirmed, so an incomplete label never creates drafts.

### D3. Send clears only the sent draft
After a successful send the sent draft is removed and the chosen key becomes `null` (table line "Choose table", unchanged from today). Errors keep the draft and its `sendKey` as today. The send captures the draft object at start, so a table switch cannot happen mid-send (UI is disabled while `_sending`, as today).

### D4. Open-order markers in the picker
`_TableChips` gets the set of labels with lines and shows a badge (e.g. small dot / receipt icon plus item count) on those chips. Labels typed manually that are not configured tables are not shown as chips; they are reachable by typing them again. (Rare; accepted.)

### D5. Collapsible phone panel
In compact mode `_DraftPanel` renders a header bar: table line, customer field (if on), "N items · CHF total", an expand/collapse chevron, and the send button(s). Expanded, the lines list appears above the total with a max height of ~50 % of the body (instead of 30 %), scrolling beyond. The `expanded` flag lives in `DraftStore` (not per draft), defaults to `false`, and is not touched by `_addItem`. On add, the item count/total change provides the feedback (a short `SnackBar` is not used because it would cover the send button). Wide layout unchanged.
- *Alternative:* modal bottom sheet for the lines. Rejected: the sheet covers the menu and needs its own state sync like the table picker; an in-place panel is simpler and lets the waiter keep tapping tiles while expanded.

### D6. Row-based tile layout
Replace the fixed-aspect `GridView` with a `ListView.builder` of rows: column count = `ceil(width / 180)` (same as today's `maxCrossAxisExtent: 180`), items chunked into rows in display order. Row height = image-tile height (column width / 0.8) if any item in the row has an image, else compact height (~76 logical px: two-line name + price/duration). In a mixed row the compact tiles stretch to the row height but keep their fill colour. This keeps strict display order and needs no new dependency.
- *Alternative:* `flutter_staggered_grid_view` masonry. Rejected: new dependency and masonry placement breaks the left-to-right display order waiters rely on.
- *Alternative:* separate sections for image and non-image items. Rejected: changes ordering.

### D7. Fill colours
A second fixed palette `itemFillColors` of ~10 light tints (Material 100/200 tones) with dark text (`Colors.black87`), each verified for ≥ 4.5:1 contrast. The fill index is the item's position in the full, unfiltered menu (`categories` flattened) modulo palette length, so neighbours differ and the colour is stable under a filter — same technique as `categoryColors`. The border keeps `categoryColors` at width 2. Image tiles that fail to load keep `ItemPlaceholder` in an image-sized tile (spec scenario "Image cannot be loaded").

## Risks / Trade-offs

- [Drafts lost on app close / crash] → Accepted by the user (memory only); mentioned in release notes.
- [Mixed rows waste some space] → Only rows containing an image are tall; restaurants with no or all images get the full benefit.
- [Adjacent categories may start with the same fill colour at a boundary] → The border colour differs there, so tiles stay distinguishable.
- [Waiter forgets a parked order] → Markers in the picker; the chosen table is always visible.
- [Existing tests rely on `GridView` and the 30 % lines height] → Update the finders and phone-layout tests in the same change.
- [Feature `tables` toggled off while drafts exist] → Table drafts are kept in the store but unreachable until `tables` is on again; the `null` draft is used meanwhile. Acceptable for a rare admin action.

## Migration Plan

App-only release; no data migration. Rollback = previous app build.
