# Tasks

## 1. Draft store (design D1)

- [x] 1.1 Add `app/lib/orders/draft_store.dart` with `OrderDraft` (lines, customer, sendKey) and `DraftStore` (`ChangeNotifier`: drafts keyed by upper-cased table label or `null`, current key, `expanded` flag, labels with lines, remove empty drafts); verify with a new unit test `app/test/draft_store_test.dart` (switch, take along/append, leave, clear after send, empty drafts dropped)
- [x] 1.2 Create the store in `_HomeShellState` and pass it to `OrderScreen`; verify `flutter analyze` is clean and the existing `orders_test.dart` still passes

## 2. Order screen keeps drafts per table (spec "Open orders kept per table", design D1, D3)

- [x] 2.1 Move `_lines`, `_customer`, `_sendKey`, and the chosen table in `OrderScreen` to the current `OrderDraft`; keep the picker's `TextEditingController` only for typing; verify a widget test in `orders_test.dart`: add 2 lines for table "3", open History, return → table "3" with 2 lines
- [x] 2.2 After a successful send remove only the sent draft and reset the current key; verify widget tests "Sending keeps the other open orders" and the updated "Order screen resets after sending"
- [x] 2.3 Verify widget tests for "Logout discards open orders" and, in `salon_orders_test.dart`, "Without tables" (lines and customer survive a section switch)

## 3. Table switch question and markers (spec "Ask before moving lines to another table", design D2, D4)

- [x] 3.1 Implement `_switchTo(label)` for chip picks and confirmed typed labels: no question for same table / empty draft / no-table lines (merge), otherwise a dialog "Take along to table X" / "Leave at table Y", dismiss = no change; verify widget tests for all six scenarios of the requirement
- [x] 3.2 Update the existing "Change the table" test in `orders_test.dart` to the new question; verify the test suite passes
- [x] 3.3 Mark chips of tables with an open order in `_TableChips` (badge with item count, key `table-chip-open-<number>`); verify widget test "Open orders marked in the picker"

## 4. Collapsible order on phones (spec "Collapsible order on phones", design D5)

- [x] 4.1 In compact mode render a summary bar (table line, customer, "N items · CHF total", expand/collapse control with key `order-expand`, send buttons); lines only when expanded, max ~50 % of the height; `expanded` read from and written to the store; verify widget tests "More products visible", "Expand and collapse", "Adding keeps it collapsed", "Send while collapsed" at 400×800
- [x] 4.2 Update the existing phone-layout tests in `orders_test.dart` (30 % lines height, empty-draft space) to the collapsed default; verify "Tablet keeps the lines" at 1280×900 (no `order-expand`)

## 5. Compact coloured tiles (spec menu-catalog "Compact coloured tiles without image", "Item images", "Waiter menu view", design D6, D7)

- [x] 5.1 Add `itemFillColors` (≈10 light tints) to `menu_browser.dart` with a unit test asserting each has ≥ 4.5:1 contrast against the tile text colour
- [x] 5.2 Replace the `GridView` in `MenuBrowser` with a row-based `ListView` (columns from width / 180, tall rows only when a row contains an image item, strict display order); verify `menu_view_test.dart` tests that image-less tiles are lower than image tiles and more tiles are visible
- [x] 5.3 Make `MenuTile` render a compact tile (name, price, duration; fill colour from the item's index in the unfiltered menu; category border kept) for items without image, and keep `ItemPlaceholder` in an image-sized tile only when an image fails to load; verify tests "Neighbours differ in colour", "Fill colour stays with a filter", "Image cannot be loaded", and update the existing placeholder assertions in `menu_view_test.dart`
- [x] 5.4 Update test finders that scroll `find.byType(GridView)` (`orders_test.dart`, others found by grep) to the new scrollable; verify `flutter test` passes

## 6. Integration check

- [x] 6.1 Run `flutter analyze` and `flutter test` in `app/`, then check manually on a phone-sized web build: park two tables, switch sections, take along/leave, collapse/expand, compact coloured tiles in order screen and menu section
