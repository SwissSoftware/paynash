# Design

## Context

See proposal.md for why. The relevant current state:

- `dining_table (id, number, name, active, created_at)` comes from `V7__dining_tables.sql`. Orders keep only `orders.table_label` as text, so nothing references `dining_table`. The latest migration is `V17`.
- `GET /tables` (`TableController`) returns a JSON array of `{id, number, name}` for active tables, sorted naturally in `TableService`. Admin CRUD is at `/admin/tables` (`TableAdminController`). Both are gated by `@RequiresFeature(Feature.TABLES)`.
- Menu categories already solve "named, ordered, admin-managed list": `category (id, name, display_order)` with a case-insensitive unique name index, and `PUT /admin/categories/order` taking `{ids: [...]}` (`MenuAdminController`, `MenuAdminService.reorderCategories`).
- In the app, `OrderScreen` (`app/lib/orders/order_screen.dart`) reloads menu and tables on the 3 s `Polling` cycle. `_TablePicker` shows a single scrolling row of chips on phones and a wrapping block (max 150 px) on tablets. The `table-input` field is 110 px wide on phones and full width with an icon on tablets.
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
`V18__table_groups.sql` adds `table_group (id, name VARCHAR(60), display_order INTEGER)` with a unique index on `lower(name)`, and `dining_table.group_id BIGINT NULL REFERENCES table_group(id) ON DELETE SET NULL`.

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
- Tapping a tab only changes `_selectedGroupId`. Sending does not touch it.
- Tapping the star saves the selected group as favorite. A long press on a tab saves that group as favorite and selects it. The star is filled when the selected group is the favorite. Neither changes the draft lines or the table field.
- When no group has active tables, there are no tabs and the picker shows all tables, which is today's behavior.

### D6: Layout
- The table field is a fixed ~110 px wide, without prefix icon, on all sizes.
- Tablet: one row `[field] [tabs (horizontal scroll)] [star]`, below it the wrapping chip block for the selected group (existing 150 px max height).
- Phone: row 1 `[tabs (horizontal scroll)] [star]`, row 2 `[field] [chips (horizontal scroll)]` as today.
- Without tabs, the tablet puts the field before the chips in the same row structure; the phone layout is unchanged.
- Tabs are `ChoiceChip`s (or a compact segmented row) with keys `table-group-<id>` and `table-group-all`, the star has key `table-group-favorite`, so widget tests can find them.

## Risks / Trade-offs

- [A waiter gets a new phone or reinstalls the app] → The favorite is lost and must be set once again; one tap.
- [An admin renames or reorders groups mid-shift] → The favorite is stored by id, so it survives renames. The new names and order appear on the next poll.
- [Many groups do not fit in one row] → The tab row scrolls horizontally; with "All" first, the most important entries stay visible.
- [Old app build against the new backend] → It ignores `groupId` and never calls `/table-groups`, so it shows the flat list as today.

## Migration Plan

- `V18__table_groups.sql` only adds a table and a nullable column; existing tables get `group_id = NULL`. No backfill.
- Deploy the backend first, then the app. Until the admin creates groups, the order screen looks as before (no tabs, only the narrower field).
- Rollback: deploy the previous build. `table_group` and `group_id` can stay, since the old code ignores them.
