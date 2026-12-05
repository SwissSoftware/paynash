# Tasks

## 1. Picker opens on the favorite (spec "Favorite table group", "Pick a table by group", design D1, D3)

- [x] 1.1 Add `_openingGroup()` to `_OrderScreenState` and set `_selectedGroupId` from it (then `_dropHiddenGroup()`) at the start of `_openPicker()`; verify `flutter analyze` is clean
- [x] 1.2 In `app/test/orders_test.dart` group "table groups", replace "the selected group stays after sending" with "favorite again after sending" (favorite "Row 1", select "Row 2", send table 3 → picker opens on "Row 1"), and add "new order opens on the favorite" (select another tab, close without picking, reopen → favorite) and "no favorite opens on All"; verify these tests pass
- [x] 1.3 Update the tests that expect the last tab to stay: "the selected group and the favorite stay when the picker is closed and reopened" (now: favorite selected and starred after reopening) and the phone/tablet "field in the picker is narrow ... typed table of another group is sent" (after sending: "All", as there is no favorite); verify the "table groups" group passes

## 2. Chosen table outside the favorite (spec "Picker opens on the chosen table's group", design D1, D2)

- [x] 2.1 Add widget tests for the five scenarios of the requirement (chosen table in another group → its group with chip selected; ungrouped "T9" → "All"; table in the favorite group → favorite; typed "99" → favorite; switched from parked table 3 to table 1 → favorite); verify they pass with the `_openingGroup()` rule from 1.1

## 3. Integration check

- [x] 3.1 Run `flutter analyze` and `flutter test` in `app/` and verify both pass; then check on a phone-sized build: set a favorite, browse another row, close and reopen, send an order, change a table chosen in another row
