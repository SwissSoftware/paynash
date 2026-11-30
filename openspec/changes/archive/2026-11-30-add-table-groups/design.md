# Design

## Context

See proposal.md for why. The relevant current state:

- `dining_table (id, number, name, active, created_at)` comes from `V7__dining_tables.sql`. Orders keep only `orders.table_label` as text, so nothing references `dining_table`. The latest migration is `V17`.
- `GET /tables` (`TableController`) returns a JSON array of `{id, number, name}` for active tables, sorted naturally in `TableService`. Admin CRUD is at `/admin/tables` (`TableAdminController`). Both are gated by `@RequiresFeature(Feature.TABLES)`.
- Menu categories already solve "named, ordered, admin-managed list": `category (id, name, display_order)` with a case-insensitive unique name index, and `PUT /admin/categories/order` taking `{ids: [...]}` (`MenuAdminController`, `MenuAdminService.reorderCategories`).
- In the app, `OrderScreen` (`app/lib/orders/order_screen.dart`) reloads menu and tables on the 3 s `Polling` cycle. `_TablePicker` shows a single scrolling row of chips on phones and a wrapping block (max 150 px) on tablets. The `table-input` field is 110 px wide on phones and full width with an icon on tablets.
- The admin Tables screen (`app/lib/admin/tables_screen.dart`) shows a separate group list on top and all tables below in one flat list, each with its own delete button and confirmation (`DELETE /admin/tables/{id}`). No admin screen has a multi-select yet, and the backend has no bulk endpoint.
- `shared_preferences` is already a dependency (used by `SharedPreferencesTokenStore`). `HomeShell` has the `SessionController`, which knows the logged-in user's `id`.

## Goals / Non-Goals

**Goals:**
- Older app builds keep working against the new backend.
- Group filtering, favorite, and the selected tab live entirely in the app; the backend only stores groups and assignments.

**Non-Goals:**
- No server-side user preferences. The favorite is device-local (see D4).
- No drag-and-drop of tables inside a group. Tables inside a group keep the natural number order.

## Decisions

### D1: `table_group` table and nullable `dining_table.group_id`
`V19__table_groups.sql` adds `table_group (id, name VARCHAR(60), display_order INTEGER)` with a unique index on `lower(name)`, and `dining_table.group_id BIGINT NULL REFERENCES table_group(id) ON DELETE SET NULL`.

*Why:* One group per table is what the waiters need, and `ON DELETE SET NULL` gives "deleting a group keeps its tables" for free. The shape mirrors `category`, so service and tests can follow the same pattern.
*Alternative:* a join table for many-to-many. Rejected: no use case, and it makes "the tables of this tab" ambiguous.

### D2: Group endpoints mirror categories
- Admin (under `/admin`): `GET /admin/table-groups`, `POST /admin/table-groups`, `PUT /admin/table-groups/{id}` (rename), `PUT /admin/table-groups/order` (`{ids}`), `DELETE /admin/table-groups/{id}`. New groups get `display_order = max + 1`.
- `POST/PUT /admin/tables` accept an optional `groupId`. An unknown `groupId` is a 400 field error on `groupId`. `AdminTableView` gains `groupId`.
- Errors use the existing `ApiException` / `Problems` format; duplicate name is a 400 field error on `name`, unknown id 404.
- All endpoints stay behind `@RequiresFeature(Feature.TABLES)`.

### D3: Waiter data: `groupId` on tables plus `GET /table-groups`
`GET /tables` stays a JSON array and each entry gains `groupId` (nullable). A new waiter endpoint `GET /table-groups` returns all groups `{id, name}` in display order. The app decides which tabs to show (groups with at least one active table).

*Why:* Changing `GET /tables` into an object `{groups, tables}` would break app builds already installed on the waiters' phones. Adding a field is backward compatible. The extra request per poll is one tiny query.
*Alternative:* embed the group name in each table. Rejected: it loses the admin order and makes renames look like new groups in the app.

### D4: Favorite stored locally per user
The app stores the favorite group id in `shared_preferences` under `favoriteTableGroup.<userId>`. A small `TableGroupPrefs` class (load/save) is injected into `OrderScreen` from `HomeShell`, so widget tests can use an in-memory fake.

*Why:* Each waiter has their own phone, so device storage is enough and needs no backend, migration, or API. Keying by user id keeps favorites apart if someone logs in on a colleague's phone.
*Alternative:* `app_user.favorite_table_group_id` on the server. Rejected for now: more work, and nothing in the current use needs cross-device sync.

### D5: Selected tab is screen state
`OrderScreen` keeps `_selectedGroupId` (`null` = "All"):
- On first load after `initState` (app start or login creates a new `OrderScreen`), it is set to the stored favorite.
- On every poll, if the selected group is no longer shown (deleted or no active tables), it falls back to "All". The stored favorite is not cleared, so it applies again if the group comes back.
- Tapping a tab only changes `_selectedGroupId`. Sending does not touch it. The selected tab lives in `OrderScreen`, not in the sheet, so it survives closing and reopening the sheet (D9).
- Tapping the star saves the selected group as favorite. A long press on a tab saves that group as favorite and selects it. The star is filled when the selected group is the favorite. Neither changes the draft lines or the table field.
- When no group has active tables, there are no tabs and the sheet shows all tables.

### D6: Layout
- The order panel shows one table line instead of the picker: `Table 12 . Row 2  [change]` (the group only if the table is configured and grouped, the name if set), or `Choose table` with an error text when sending failed for a missing table. Key `table-line`. Tapping it opens the sheet (D9). Same on phone and tablet.
- Sheet content, top to bottom: `[tabs (horizontal scroll)] [star]` (only with tabs), `[field ~110 px, no prefix icon]`, then the wrapping chip block of the selected group, which scrolls inside the sheet. The 150 px cap of the old picker no longer applies.
- Tabs are `ChoiceChip`s with keys `table-group-<id>` and `table-group-all`, the star has key `table-group-favorite`, the field keeps `table-input`, chips keep `table-chip-<number>`, so existing widget tests only need to open the sheet first.

### D7: Admin table list grouped by group
The Tables screen builds one section per group from `adminGroups()` (admin order) and a last "No group" section, and puts each table into the section of its `groupId`, keeping the natural order from `list()`. The section header carries the group name, the table count, and the existing rename (tap), move up/down, and delete actions, so the separate group list is removed. "No group" has no actions and is hidden when it is empty; empty groups are shown with "No tables". Keys: `group-<id>` for the header (as today), `group-none` for the "No group" header.

*Why:* No new data is needed; this is only a different arrangement of what the screen already loads.
*Alternative:* collapsible `ExpansionTile`s. Not now: with a handful of groups a plain list is quicker to scan; can be added later without spec changes.

### D8: Deleting several tables
- Backend: `POST /admin/tables/delete` with `{ids: [...]}` deletes the given tables in one transaction and returns 204. Ids that do not exist are ignored (another admin may have deleted them already), so the call is idempotent. An empty or missing `ids` list is a 400 field error on `ids`. Same `@RequiresFeature(Feature.TABLES)` and admin-only access as the other table endpoints. `DELETE /admin/tables/{id}` stays for older app builds.
- App: a "Select" button (key `table-select`) or a long press on a table enters selection mode. In selection mode a tap toggles a table (checkbox, key `table-check-<number>`), and a checkbox in each section header (key `group-check-<id>` / `group-check-none`) selects or clears all tables of that section (tristate when partly selected). A bottom bar shows `<n> selected`, `Cancel`, and `Delete <n>` (key `table-delete-selected`). One confirmation dialog ("Delete <n> tables?", key `tables-delete-confirm`), then one request and a reload; selection mode ends. While in selection mode, row taps do not open the edit dialog, and the add button is hidden.

*Why:* One request in one transaction gives all-or-nothing and a single reload. Deleting tables never touches orders (they keep only the label), so nothing can block a single table and partial failures would only come from the network.
*Alternative:* call `DELETE /admin/tables/{id}` once per table from the app. Rejected: no backend change, but it can stop half-way and needs N reloads.

### D9: Table picker as a bottom sheet
`OrderScreen` opens the picker with `showModalBottomSheet` (scroll-controlled, max about 80 % of the height). The sheet gets the tables, groups, selected and favorite group, and the table controller from `OrderScreen` and calls back into it, so all state stays in `OrderScreen` and polling updates reach the open sheet (the sheet listens to a `ValueNotifier` or rebuilds via `StatefulBuilder`).
- Tapping a chip sets the table and closes the sheet.
- The field gets focus only when the waiter taps it. Typing does not close the sheet; `Enter`/"Done" closes it when the text is a valid label. Closing by swiping or tapping outside keeps whatever is in the field.
- Selecting a tab or setting the favorite keeps the sheet open.
- Sending without a valid table shows the error on the table line and opens the sheet. The sheet never opens on its own otherwise, also not on app start.
- After a successful send the table is cleared, so the line shows `Choose table` again; the selected tab is kept (D5).

*Why:* The picker is needed once per order but took up to two rows on phones and up to ~200 px on tablets permanently. A sheet gives that space to the products and gives the tables more room when the picker is open.
*Alternative:* collapse the picker inline after a table is picked. Rejected: while no table is chosen it still takes the space, which hurts waiters who add products first.

## Risks / Trade-offs

- [A waiter gets a new phone or reinstalls the app] → The favorite is lost and must be set once again; one tap.
- [An admin renames or reorders groups mid-shift] → The favorite is stored by id, so it survives renames. The new names and order appear on the next poll.
- [Many groups do not fit in one row] → The tab row scrolls horizontally; with "All" first, the most important entries stay visible.
- [Old app build against the new backend] → It ignores `groupId` and never calls `/table-groups`, so it shows the flat list as today; it deletes tables one by one with the existing endpoint.
- [One extra tap per order to open the sheet] → Picking a chip closes the sheet in the same tap, so the total is two taps; the gained product space is worth it. Typing remains possible inside the sheet.
- [Admin deletes the wrong tables in bulk] → One confirmation dialog naming the count; orders are unaffected, and tables can be re-created.
- [Tables change while the sheet is open] → The sheet shows the polled data; if the typed or picked table disappears, sending still works with the label, as for manual entry.

## Migration Plan

- `V19__table_groups.sql` only adds a table and a nullable column; existing tables get `group_id = NULL`. No backfill.
- Deploy the backend first, then the app. Until the admin creates groups, the table picker sheet shows only the field and the table list, without tabs.
- Rollback: deploy the previous build. `table_group` and `group_id` can stay, since the old code ignores them.
