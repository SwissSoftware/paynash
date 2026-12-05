# Proposal

## Why

Waiters lose the order they are building as soon as they switch to another section (e.g. History) or pick another table, because the order screen keeps a single draft that is rebuilt with the screen. On phones the draft panel also takes a fixed share of the height, so fewer products are visible, and items without an image get the same large tile with an identical grey placeholder, which makes them hard to tell apart.

## What Changes

- Open orders (drafts) are kept per table on the device for the duration of the login session. Switching sections and coming back shows the draft again. A waiter can build drafts for several tables in parallel and return to each one by picking its table; tables with an open draft are marked in the table picker.
- Picking another table while the current table has lines asks the waiter whether to take the lines along to the new table or leave them at the current table. **BREAKING** (behavior): today the lines silently move to the new table.
- Sending clears only the draft of the sent table; other open drafts stay.
- Drafts live in memory only: they are discarded when the app is closed or the user logs out.
- On phones the list of order lines can be collapsed. Collapsed, the order shows one compact bar with the table, the number of items, the total, and the send button; the waiter expands it to see and edit the lines and closes it again. It starts collapsed, and adding an item does not open it.
- Items without an image get a compact tile (name, price, duration) instead of the full-height image tile, filled with a colour that differs from neighbouring items. The category border colour stays. This applies to the waiter menu view everywhere it is used (order screen and menu section).

## Capabilities

### New Capabilities

_None._

### Modified Capabilities

- `order-taking`: new requirements for open orders per table kept while switching sections and tables, asking before moving lines to another table, and a collapsible order panel on phones; "Create and send an order" and "Table picker sheet" scenarios change accordingly.
- `menu-catalog`: "Item images" (item without image) and "Waiter menu view" change: compact, individually coloured tiles for items without an image, category border kept.

## Impact

- App only (Flutter, `app/lib`); no backend, API, or database change.
- `app/lib/orders/order_screen.dart`: draft state moves into a draft store owned by `HomeShell` (lives as long as the login); table switch dialog; collapsible phone panel; open-draft markers on table chips.
- `app/lib/home/home_shell.dart`: owns the draft store and passes it to `OrderScreen`.
- `app/lib/menu/menu_browser.dart`: row-based tile layout with compact tiles and fill colours for items without image; affects `MenuScreen` too.
- Tests: `app/test/orders_test.dart`, `app/test/menu_view_test.dart`, `app/test/salon_orders_test.dart` need updates and new cases.
