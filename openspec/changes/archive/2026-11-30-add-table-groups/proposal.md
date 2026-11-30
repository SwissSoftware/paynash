# Proposal

## Why

On the New order screen all active tables are shown as one flat list of chips. With many tables a waiter has to scroll through the whole list (on a phone a single long horizontal row) before every order, although each waiter usually serves only one row or area. Grouping tables into rows such as "Row 1" or "Terrace" and letting each waiter open the order screen on their own favorite row makes picking a table faster. The table picker also takes space from the products all the time, although the waiter needs it only once per order. On the admin side, the Tables screen lists all tables in one flat list, so the admin cannot see which tables belong to which row, and removing many tables, for example a whole terrace at the end of the season, needs one delete and one confirmation per table.

## What Changes

- Admins can create, rename, reorder, and delete **table groups** (for example "Row 1", "Row 2", "Terrace"). Each table belongs to at most one group. Deleting a group keeps its tables, which become ungrouped.
- The admin table form gets a group field.
- The admin Tables screen lists the tables under their group: one section per group in admin order, with rename, move up/down, and delete in the section header, and a "No group" section last. Empty groups are still shown. This replaces the separate group list.
- Admins can select several tables, also all tables of a group at once, and delete them with one confirmation. The backend gets an endpoint that deletes several tables in one transaction. Groups are still deleted one by one.
- The waiter table list (`GET /tables`) also returns the groups and each table's group.
- On the New order screen, the waiter sees group tabs in admin order plus an "All" tab. The chips show only the tables of the selected group; "All" shows every active table, including ungrouped ones. Groups without active tables are not shown.
- Each waiter can mark one group as their **favorite** with one tap, at any time, also while an order is being built. The favorite is stored on the waiter's device, per logged-in user. Setting a favorite also switches to that group.
- The order screen opens on the favorite group when the app starts or the user logs in. Without a favorite, or when the favorite group no longer exists, it opens on "All". After sending an order the screen stays on the group currently selected.
- The table picker (group tabs, favorite star, entry field, chips) moves into a bottom sheet on all screen sizes. The order panel keeps a single line with the chosen table and its group, or "Choose table". Picking a chip or confirming a typed label closes the sheet. Sending without a table opens the sheet. The sheet does not open by itself, so a waiter can add products first.
- The table entry field in the sheet has a small fixed width (about 110 px). Typed labels are still matched against all tables, regardless of the selected group.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `table-management`: new requirements for table groups (create, rename, reorder, delete, assign tables) and for the admin table list grouped by group; deleting tables also allows several at once; the waiter table list also returns groups.
- `order-taking`: new requirements for picking a table by group, a per-waiter favorite group, and the table picker as a bottom sheet with the chosen table always visible.

## Impact

- **Backend** (`backend/src/main/java/ch/paynash/pos/table/`): migration `V19__table_groups.sql` (new `table_group` table, nullable `dining_table.group_id`), group admin endpoints under `/admin/table-groups`, a group field on the table admin endpoints, `POST /admin/tables/delete` for deleting several tables, and groups in `GET /tables`. Orders, tickets, history, and export do not change, because orders keep only the table label.
- **App** (`app/lib/`): the admin Tables screen grouped by group with a selection mode for deleting several tables, and a group field in the table dialog (`app/lib/admin/tables_screen.dart`, `tables_api.dart`); the table line and the table picker sheet with group tabs, favorite star, and the compact field on the New order screen (`app/lib/orders/order_screen.dart`); the favorite is stored with the existing `shared_preferences` dependency.
- **Compatibility**: without any groups the table picker sheet shows only the table list, no tabs. `GET /tables` keeps its current fields and only adds new ones.
- **Out of scope**: floor plans, a table in several groups, favorites synced across devices, several favorites per waiter, and admins assigning rows to waiters, selecting groups for deletion, and deleting a group together with its tables.
