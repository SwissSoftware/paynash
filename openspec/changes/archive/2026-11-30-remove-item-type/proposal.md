# Proposal

## Why

Every menu item still has a type (`food`, `drink`, or `service`) that the admin must pick when creating it. Since `printer-category-routing`, printing follows the category, not the type. The type is now used only for a coloured badge and tile border, for the `item_type` column of the CSV export, and to allow a duration only on services. The waiter app is meant to show the uploaded images, and waiters tap the image, so the badge is not needed. Nobody relies on the export column. The type is now an extra step with no benefit, and the spec still says it is "required for printer routing", which is no longer true.

## What Changes

- **BREAKING** Menu items no longer have a type. The admin item dialog drops the Food/Drink/Service selector. The admin API no longer accepts `type`, and the menu and order APIs no longer return it.
- Order lines no longer store a type snapshot. The type of past order lines is dropped.
- The waiter app no longer shows a type badge on menu tiles, order lines, the order detail, the station screen, or the admin list. The tile border is coloured by category instead of by type, picked automatically from a fixed palette, so items of one category stand out together under "All".
- An item without an image shows a neutral placeholder with its name, the same for every item. The separate service placeholder with a service icon is no longer used.
- Any item MAY have a duration in minutes (5 to 600). This was allowed only for services before. The duration field is shown for every item in the admin dialog, and items without a duration look as before.
- **BREAKING** The CSV order export drops the `item_type` column. All later columns move one position to the left.

## Capabilities

### New Capabilities

_None._

### Modified Capabilities

- `menu-catalog`: items have no type; the "missing type rejected" rule goes away; the duration becomes optional for every item; placeholder tiles become neutral; tiles are coloured by category instead of by type; the separate service placeholder requirement is removed.
- `order-taking`: order lines no longer keep a type snapshot; the separate "Service lines" requirement merges into the general order-lines requirement, since services are no longer a distinct kind of item.
- `order-export`: the CSV layout loses the `item_type` column.

## Impact

- **DB:** a new migration drops `menu_item.type` with its check constraint, the constraint that limits `duration_min` to services, and `order_line.type_snapshot`. The type data cannot be recovered after the migration.
- **Backend:** `ItemType` is removed. Affected code: `MenuItem`, `MenuRepository`, `MenuAdminService` (`ItemInput`, duration validation), `MenuAdminController` and `WaiterMenuController` views, `OrderLine`, `OrderRepository`, `OrderService`, `OrderController` (`LineView`, OpenAPI text), and `OrderExportController`. Test helpers such as `OrderTestSupport.item(...)` and the tests under `order/`, `printing/`, `menu/`, and `export/` that pass an `ItemType`.
- **App:** `ItemType`, `ItemTypeVisuals`, and `ItemTypeBadge` are removed from `menu_models.dart` and `item_visuals.dart`. Affected files: `menu_admin_api.dart`, `menu_admin_screen.dart` (type selector, duration field, image placeholder), `menu_browser.dart` (tile border, badge, `ItemPlaceholder`), `order_models.dart`, `order_screen.dart`, `order_detail_screen.dart`, `station_order_screen.dart`, and the tests `menu_view_test.dart`, `menu_admin_test.dart`, and `support/fake_backend.dart`.
- **API clients:** an older app version expects `type` in menu and order responses and fails to parse them. The app and backend must be deployed together.
- **Out of scope:** category icons and admin-chosen category colours, and changes to printer routing, invoices, or sales reports, which don't use the type.
