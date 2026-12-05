# Proposal

## Why

Waiters mark a favorite table group so the picker opens on their own section, but today the favorite only applies when the order screen is created (app start, login, section switch). Within the screen the picker keeps the last selected tab, also after sending, so a waiter who once looked at another row has to switch back to their own row for every following order.

## What Changes

- The table picker opens on the waiter's favorite group every time it is opened, not only after app start or login.
- Exception: when the order being built already has a table that is outside the favorite group, the picker opens on that table's group ("All" for a table without group), so the chosen table is visible to change it.
- After an order is sent, the next order starts on the favorite again. **BREAKING** (behavior): today the last selected tab stays after sending (scenario "Selected group stays after sending").
- Selecting a tab still never changes the favorite; the selection only lasts while the picker is open.
- Without a favorite (or when the favorite is not shown), the picker opens on "All", as today at app start.

## Capabilities

### New Capabilities

_None._

### Modified Capabilities

- `order-taking`: "Pick a table by group" (the selected tab no longer stays after sending) and "Favorite table group" (the picker opens on the favorite every time, with the chosen-table exception).

## Impact

- App only (Flutter): `app/lib/orders/order_screen.dart` (where the picker's selected group is set); no backend, API, or stored data change. The favorite storage (`TableGroupPrefs`) stays as it is.
- Tests: `app/test/orders_test.dart`, group "table groups" (tests that expect the last tab to stay after sending or after closing and reopening the picker change; new tests for the favorite and the chosen-table exception).
