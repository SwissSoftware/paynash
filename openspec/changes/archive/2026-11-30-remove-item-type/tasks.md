# Tasks

## 1. Database

- [x] 1.1 Add `backend/src/main/resources/db/migration/V18__remove_item_type.sql`. It drops `menu_item_duration_service_check`, `menu_item_type_check`, `menu_item.type`, `order_line_type_snapshot_check`, and `order_line.type_snapshot`, and keeps the 5 to 600 range check on `duration_min`. Verify that Flyway applies it on a fresh Testcontainers database when the backend tests start (task 2.6).

## 2. Backend

- [x] 2.1 Delete `menu/ItemType.java`. Remove the type from `MenuItem`, `MenuRepository` (select list, `insertItem`, `updateItem`, row mapper), `MenuAdminService.ItemInput`, `MenuAdminController.ItemView`, and `WaiterMenuController.MenuItemView`. Verify that `./mvnw compile` passes with `-Xlint:all` and warnings as errors.
- [x] 2.2 In `MenuAdminService.duration`, drop the `SERVICE` check and keep the 5 to 600 range check. Adapt or add tests under `menu/` for a duration on any item, the 0/900 rejection, and saving an item without `type`. Verify that `./mvnw test -Dtest='Menu*'` passes.
- [x] 2.3 Remove the type from `OrderLine`, `OrderRepository` (`insertLine`, row mapper), `OrderService` (the line insert), and `OrderController.LineView`, including the OpenAPI description text that mentions the type. Verify that `./mvnw compile` passes.
- [x] 2.4 Remove `item_type` from the header, the query, and the row writer in `OrderExportController`. Update `export/OrderExportTest.java` to check the new 12-column header and the "Row content" values. Verify that `./mvnw test -Dtest=OrderExportTest` passes.
- [x] 2.5 Drop the `ItemType` parameter from the test helpers (`OrderTestSupport`, `PrintingTestSupport`, `InvoiceTestSupport`, and the helpers in the printing tests) and from all their callers in `order/`, `printing/`, `station/`, `invoice/`, and `common/`. Remove the assertions on `line.type()`. Verify with `grep -rn ItemType backend/src` that nothing is left.
- [x] 2.6 Run the full backend suite and verify that `cd backend && ./mvnw test` passes.

## 3. App

- [x] 3.1 Remove `ItemType` from `menu/menu_models.dart`, and remove `type` parsing and fields from `menu_models.dart`, `orders/order_models.dart`, and `admin/menu_admin_api.dart` (`AdminItem` and the item input no longer read or send `type`). Verify that `flutter analyze` reports only errors at the call sites handled in 3.2 to 3.4.
- [x] 3.2 Delete `ItemTypeVisuals` and `ItemTypeBadge` from `menu/item_visuals.dart`, or the whole file if nothing else is left. Remove the badge from `menu_browser.dart`, `orders/order_screen.dart`, `orders/order_detail_screen.dart`, `station/station_order_screen.dart`, and `admin/menu_admin_screen.dart` (list). Make `ItemPlaceholder` show the name with a neutral image icon. Verify in `menu_view_test.dart` that tiles have no badge, that an item without an image shows the name placeholder, and that the duration still shows as "60 min".
- [x] 3.3 In the admin item dialog (`menu_admin_screen.dart`), remove the type selector, its error text, `_type`, and `_services`. Always show the optional duration field and always send its value. Use the neutral placeholder for the image preview. Verify in `menu_admin_test.dart` that the dialog shows no type selector, that saving sends no `type`, and that the duration is saved for a non-service item.
- [x] 3.4 Update `test/support/fake_backend.dart` so menu, admin, and order responses carry no `type` and duration is accepted for every item. Verify that `cd app && flutter analyze && flutter test` passes.
- [x] 3.5 Colour the `MenuTile` border by category: `MenuBrowser` picks a colour from a fixed 8-colour palette by the category's index in the full list and passes it to the tile. Verify in `menu_view_test.dart` that two items of one category share a border colour, an item of another category has a different one, and the colour stays the same when filtering by its category.

## 4. Integration

- [x] 4.1 Run the backend locally against the dev database (V18 applied on startup) and the web app. Check that you can create an item without choosing a type, with and without a duration, that menu tiles show only image, name, and price (and the duration if set), that an order can be sent and printed, and that the CSV export has no `item_type` column.

## Workflow follow-up

- Release the backend and app together (see design.md, Risks). Take a database backup before the update, because V18 cannot be undone.
- Archive the change after review. Then update the Purpose section of `openspec/specs/menu-catalog/spec.md` by hand, because it still mentions the item type.
