# Tasks

## 1. Backend: table groups (spec: table-management)

- [x] 1.1 Add `V18__table_groups.sql` with `table_group (id, name VARCHAR(60), display_order)`, a unique index on `lower(name)`, and `dining_table.group_id` nullable FK with `ON DELETE SET NULL` (design D1). Verify with `TableSchemaTest`: duplicate name with different case fails, deleting a group sets its tables' `group_id` to NULL
- [x] 1.2 Implement the group repository and service methods plus `/admin/table-groups` endpoints: list, create (appended last), rename, reorder via `PUT /admin/table-groups/order`, delete (design D2). Verify with tests: create, duplicate name (case-insensitive) as field error on `name`, empty and 61-character names rejected, rename, reorder, delete keeps tables ungrouped, unknown id 404
- [x] 1.3 Add optional `groupId` to `POST/PUT /admin/tables` and `AdminTableView`. Verify with tests: create in a group, move to another group, clear group, unknown `groupId` rejected as field error with nothing changed
- [x] 1.4 Add `groupId` to `GET /tables` entries and the waiter endpoint `GET /table-groups` in display order (design D3). Verify with tests: groups returned in admin order, tables carry their `groupId` or null, existing natural-order test still passes, waiter gets 403 on all `/admin/table-groups` endpoints, no session gets 401, both endpoints are blocked while `tables` is off
- [x] 1.5 Document the new endpoints and fields in OpenAPI and verify that `OpenApiTest` lists `/table-groups`, `/admin/table-groups`, `/admin/table-groups/{id}`, and `/admin/table-groups/order`

## 2. App: admin groups

- [x] 2.1 Extend `tables_api.dart` with group models and calls (`/table-groups`, `/admin/table-groups*`) and `groupId` on `TableData`. Verify with a unit test that tables with and without `groupId` parse
- [x] 2.2 On the admin Tables screen, add group management (list in order, add, rename, move up/down, delete with confirmation) and a group dropdown (with "No group") in the table dialog; show the group on each table row. Verify with widget tests in `tables_test.dart`: create a group, duplicate name shows the field error, assign a table to a group and see it in the list, delete a group and its table shows no group

## 3. App: group tabs and favorite on the New order screen (spec: order-taking)

- [x] 3.1 Add `TableGroupPrefs` (load/save favorite under `favoriteTableGroup.<userId>` in `shared_preferences`) and inject it into `OrderScreen` from `HomeShell` with the session user's id (design D4). Verify with a unit test using `SharedPreferences.setMockInitialValues`: favorites of two user ids are stored separately
- [x] 3.2 Load `/table-groups` on the order screen poll, show the tabs ("All" plus groups with active tables, in admin order) and filter the chips by the selected group; no tabs when no group has active tables (design D5). Verify with widget tests in `orders_test.dart`: selecting a group shows only its tables, "All" includes an ungrouped table, a group with only inactive tables has no tab, no groups looks like before, the selected tab stays after sending
- [x] 3.3 Add the favorite star and long press on tabs: setting a favorite saves it and selects the group, the screen opens on the stored favorite, and falls back to "All" when the favorite is not shown. Verify with widget tests: open on favorite, change favorite while a draft with lines and a table exists (draft unchanged), selecting a tab keeps the favorite, two users get their own favorite, deleted favorite opens on "All"
- [x] 3.4 Make the table field ~110 px without icon on all sizes and lay out field, tabs, star, and chips as in design D6. Verify with widget tests at phone and tablet sizes that the field is narrow and that typing "31" while another group is selected sends the order for table "31"

## 4. Integration

- [x] 4.1 Run the full backend test suite, `flutter analyze`, and `flutter test`, and verify that everything passes
