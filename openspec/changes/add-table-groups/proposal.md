# Proposal

## Why

On the New order screen all active tables are shown as one flat list of chips. With many tables a waiter has to scroll through the whole list (on a phone a single long horizontal row) before every order, although each waiter usually serves only one row or area. Grouping tables into rows such as "Row 1" or "Terrace" and letting each waiter open the order screen on their own favorite row makes picking a table faster.

## What Changes

- Admins can create, rename, reorder, and delete **table groups** (for example "Row 1", "Row 2", "Terrace"). Each table belongs to at most one group. Deleting a group keeps its tables, which become ungrouped.
- The admin table form gets a group field, and the admin table list shows each table's group.
- The waiter table list (`GET /tables`) also returns the groups and each table's group.
- On the New order screen, the waiter sees group tabs in admin order plus an "All" tab. The chips show only the tables of the selected group; "All" shows every active table, including ungrouped ones. Groups without active tables are not shown.
- Each waiter can mark one group as their **favorite** with one tap, at any time, also while an order is being built. The favorite is stored on the waiter's device, per logged-in user. Setting a favorite also switches to that group.
- The order screen opens on the favorite group when the app starts or the user logs in. Without a favorite, or when the favorite group no longer exists, it opens on "All". After sending an order the screen stays on the group currently selected.
- The table entry field gets a small fixed width (about 110 px) on all screen sizes and shares a row with the tabs or chips. Typed labels are still matched against all tables, regardless of the selected group.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `table-management`: new requirement for table groups (create, rename, reorder, delete, assign tables); the waiter table list also returns groups.
- `order-taking`: new requirement for picking a table by group, with a per-waiter favorite group and the compact table entry field.

## Impact

- **Backend** (`backend/src/main/java/ch/paynash/pos/table/`): migration `V18__table_groups.sql` (new `table_group` table, nullable `dining_table.group_id`), group admin endpoints under `/admin/table-groups`, a group field on the table admin endpoints, and groups in `GET /tables`. Orders, tickets, history, and export do not change, because orders keep only the table label.
- **App** (`app/lib/`): group management on the admin Tables screen and a group field in the table dialog (`app/lib/admin/tables_screen.dart`, `tables_api.dart`); group tabs, favorite star, and the compact field on the New order screen (`app/lib/orders/order_screen.dart`); the favorite is stored with the existing `shared_preferences` dependency.
- **Compatibility**: without any groups the order screen behaves as today (only the table list, no tabs). `GET /tables` keeps its current fields and only adds new ones.
- **Out of scope**: floor plans, a table in several groups, favorites synced across devices, several favorites per waiter, and admins assigning rows to waiters.
