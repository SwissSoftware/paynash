# Design

## Context

See proposal.md (Why). Since V15 (`printer-category-routing`), printing no longer reads the item type. What still uses it:

- **DB:** `menu_item.type` with `menu_item_type_check`, `menu_item_duration_service_check` (`duration_min IS NULL OR type = 'service'`), and `order_line.type_snapshot` with `order_line_type_snapshot_check`.
- **Backend:** the `ItemType` enum, which is carried through `MenuItem`, `MenuAdminService.ItemInput`, the admin and waiter menu views, `OrderLine`, `OrderController.LineView`, and the `item_type` column of `OrderExportController`. `MenuAdminService.duration` rejects a duration on anything but `SERVICE`.
- **App:** `ItemType` in `menu_models.dart`, `ItemTypeVisuals` and `ItemTypeBadge` in `item_visuals.dart`, the parsing of `type` in `menu_models.dart`, `order_models.dart`, and `menu_admin_api.dart`, the type selector and the type-based duration field and placeholder in `menu_admin_screen.dart`, the tile border and badge in `menu_browser.dart`, and the badges in `order_screen.dart`, `order_detail_screen.dart`, and `station_order_screen.dart`.
- **Tests:** 26 backend test classes pass an `ItemType`, mostly through the `item(...)` helpers in `OrderTestSupport` and the printing tests. App tests: `menu_view_test.dart`, `menu_admin_test.dart`, and `support/fake_backend.dart`.

Spring Boot's default Jackson setup ignores unknown JSON properties, so a request that still sends `type` is accepted and the field is ignored.

## Goals / Non-Goals

**Goals:**
- Remove the type end to end (DB, API, app) instead of hiding it, so no stale or defaulted data stays behind.
- Keep every other item behaviour unchanged: categories, images, VAT, deletion, printing, invoices, reports.

**Non-Goals:**
- Category icons, or category colours chosen by the admin (colours are automatic, see decision 4).
- Keeping API backward compatibility for older app versions (see Risks).

## Decisions

### 1. Drop the columns in one migration (V18)

`V18__remove_item_type.sql` drops `menu_item_duration_service_check`, `menu_item_type_check`, `menu_item.type`, `order_line_type_snapshot_check`, and `order_line.type_snapshot`. The range check on `duration_min` (5 to 600) stays.

*Alternative:* make the columns nullable and stop writing them. Rejected: the data would go stale, and the user confirmed that nothing reads it, including the CSV.

### 2. Remove `ItemType` completely instead of defaulting it

The enum, the fields in the records and views, and the `type` parameters of the repositories are all deleted. No default type is set behind the scenes.

*Alternative:* keep the type in the backend and let the app always send `food`. Rejected: this is the "silently wrong data" option from the exploration.

### 3. Duration for every item

`MenuAdminService.duration` keeps the 5 to 600 range check and drops the `SERVICE` check. The admin dialog always shows the optional "Duration" field. `MenuTile` already shows the duration whenever it is set, so the waiter app needs no change there.

*Alternative:* show the field only while a salon-related feature is on. Rejected for now: it adds a coupling to features, and leaving the field empty costs nothing.

### 4. Neutral placeholder, border coloured by category

`ItemPlaceholder` (in `menu_browser.dart`) and the admin dialog's image placeholder show a neutral image icon in theme colours. The tile border keeps its 2 px colour, now taken from the item's category: `MenuBrowser` maps each category to a colour from a fixed palette of 8 by its index in the full category list, and passes it to `MenuTile`. Using the full list, not the filtered one, keeps a category's colour the same under "All" and under its own filter. The first three palette colours are the old food, drink, and service colours.

*Alternative:* a colour chosen by the admin per category, stored in the DB. Rejected for now by the user: more work (migration, API, admin UI), and automatic colours are enough. Trade-off: reordering categories changes their colours. `ItemTypeBadge` and `ItemTypeVisuals` are deleted. Order, order detail, and station lines lose their leading badge and show quantity and name as their leading content, or no leading content.

### 5. CSV without `item_type`

The column is removed from the header and the row writer, and `type_snapshot` is removed from the query. No placeholder column is kept, because the user confirmed that no consumer reads the CSV by position.

### 6. Test helpers lose the type parameter

`OrderTestSupport.item(categoryId, name, type, price)` and the matching helpers in the printing tests drop the `ItemType` argument. Tests that only passed the type for routing (`printer(..., ItemType.DRINK)`, `job(id, ItemType.FOOD)`) are adapted the same way. Assertions on `line.type()` are removed.

## Risks / Trade-offs

- [An older app parses `json['type']` with `ItemType.values.byName` and crashes on responses without it] → Deploy the app (web build served by Caddy) and the backend together, as one release. Native app builds on devices must be updated at the same time.
- [The type of past order lines is lost permanently] → Accepted: nothing reads it. A database backup taken before the update still has it.
- [Without type colours, items without images are harder to tell apart] → Accepted: the plan is to upload an image for every item. The placeholder still shows the name.
- [Many test files change at once] → The changes are mechanical. Run the full backend and app test suites before merging.

## Migration Plan

1. Deploy backend and web app together. Flyway runs V18 on startup.
2. Rollback: restore the database backup taken before the update and redeploy the previous version. V18 cannot be undone without the backup.
