# Spec Delta

## ADDED Requirements

### Requirement: Open orders kept per table
The order being built SHALL be kept per table on the waiter's device while the waiter is logged in: switching to another section and back SHALL show it unchanged, and picking a table SHALL show that table's open order. Several tables MAY have an open order at once. The table picker SHALL mark tables with an open order. Open orders SHALL be discarded on logout or when the app is closed, and SHALL NOT be visible on other devices.

#### Scenario: Switch section and come back
- **WHEN** a waiter has added 2 lines for table "3", opens the order history, and returns to the order screen
- **THEN** table "3" is still chosen and its 2 lines are shown unchanged

#### Scenario: Return to a parked table
- **WHEN** table "3" has an open order with 2 lines, the waiter has left it there and switched to table "5", and later picks table "3" again
- **THEN** the order screen shows table "3" with its 2 lines

#### Scenario: Open orders marked in the picker
- **WHEN** tables "3" and "7" have open orders with lines and the waiter opens the table picker
- **THEN** the chips of tables "3" and "7" are marked as having an open order, and the other tables are not

#### Scenario: Sending keeps the other open orders
- **WHEN** tables "3" and "7" have open orders and the waiter sends the order of table "7"
- **THEN** only table "7" is cleared, and table "3" keeps its open order

#### Scenario: Logout discards open orders
- **WHEN** a waiter with an open order for table "3" logs out and logs in again
- **THEN** no table has an open order

#### Scenario: Without tables
- **WHEN** `tables` is off and a staff member adds 2 lines, opens another section, and returns
- **THEN** the 2 lines and the chosen customer, if any, are still in the order being built

#### Scenario: Not shared between devices
- **WHEN** waiter "Anna" has an open order for table "3" on her phone and waiter "Ben" picks table "3" on his phone
- **THEN** Ben sees no open order for table "3"

### Requirement: Ask before moving lines to another table
When the waiter picks or types another table while the chosen table's open order has lines, the app SHALL ask whether to take the lines along to the new table or leave them at the current table. Taking them along SHALL add them, with the order's customer if any, to the new table's open order and clear the current table. Leaving them SHALL keep them at the current table and show the new table's open order. Dismissing the question SHALL change nothing.

#### Scenario: Take the lines along
- **WHEN** table "3" has 2 lines, the waiter picks table "5", and chooses to take the lines along
- **THEN** the table line shows table "5" with the 2 lines, and table "3" has no open order

#### Scenario: Leave the lines at the table
- **WHEN** table "3" has 2 lines, the waiter picks table "5", and chooses to leave the lines at table "3"
- **THEN** the table line shows table "5" with its own open order, and table "3" keeps its 2 lines

#### Scenario: Take along to a table with an open order
- **WHEN** table "3" has 1 × "Beer", table "5" has 1 × "Cola", and the waiter picks table "5" and takes the lines along
- **THEN** table "5" has 1 × "Cola" and 1 × "Beer", and table "3" has no open order

#### Scenario: Dismiss the question
- **WHEN** table "3" has 2 lines, the waiter picks table "5", and dismisses the question
- **THEN** table "3" stays chosen with its 2 lines

#### Scenario: No question for an empty order
- **WHEN** table "3" is chosen without lines and the waiter picks table "5"
- **THEN** table "5" is chosen without a question

#### Scenario: Lines without a table
- **WHEN** no table is chosen, the waiter has added 2 lines, and picks table "5"
- **THEN** the 2 lines are added to table "5"'s open order without a question

### Requirement: Collapsible order on phones
On screens narrower than 720 pixels, the list of order lines SHALL be collapsible. Collapsed, the order SHALL show only the table line, the customer if customers are on, the number of items, the total, and the send button. The waiter SHALL be able to expand the lines with one tap and collapse them again. The order SHALL start collapsed, adding an item SHALL NOT expand it, and the chosen state SHALL stay while switching tables and sections. Wider screens SHALL keep the lines always visible.

#### Scenario: More products visible
- **WHEN** a waiter on a phone has an order with 6 lines and the lines are collapsed
- **THEN** no order lines are shown, the bar shows "6" items and the total, and the menu takes the rest of the screen

#### Scenario: Expand and collapse
- **WHEN** the waiter taps the collapsed order bar
- **THEN** the lines are shown and can be changed, and tapping collapse hides them again

#### Scenario: Adding keeps it collapsed
- **WHEN** the lines are collapsed and the waiter taps the "Cola" tile
- **THEN** the item count and total update and the lines stay collapsed

#### Scenario: Send while collapsed
- **WHEN** the lines are collapsed and the waiter taps the send button
- **THEN** the order is sent as when the lines are shown

#### Scenario: Tablet keeps the lines
- **WHEN** the screen is 1280 pixels wide
- **THEN** the order lines are always shown next to the menu, without a collapse control

## MODIFIED Requirements

### Requirement: Create and send an order
A logged-in waiter SHALL be able to build an order and send it in one step. While `tables` is on, the order SHALL have a table label: picked from the active tables (using the table's number) or, as a fallback, entered as 1 to 10 alphanumeric characters. While `tables` is off, the order SHALL have no table label. Sending SHALL save the order with status `sent`, the sending waiter, and the time sent, and SHALL hand its lines to ticket printing. An order with no lines SHALL NOT be sent. A table MAY have any number of sent orders.

#### Scenario: Send an order
- **WHEN** a waiter builds an order for table "12" with 3 lines and sends it
- **THEN** one order with status `sent` and the 3 lines is saved for table "12" with that waiter and time, and its tickets are printed

#### Scenario: Order screen resets after sending
- **WHEN** the order was sent successfully
- **THEN** the sent table's open order is empty, the order screen is ready for the next order, open orders of other tables stay, and the sent order appears in the order history

#### Scenario: Follow-up order for the same table
- **WHEN** guests at table "12" order another "Beer" after their first order was sent
- **THEN** the waiter sends a new order for table "12" with only the "Beer", and only the "Beer" is printed

#### Scenario: Empty order
- **WHEN** a waiter tries to send an order without lines
- **THEN** the system rejects it and nothing is saved or printed

#### Scenario: Double-tap send
- **WHEN** the same send request reaches the system twice, for example after a network retry
- **THEN** only one order is saved and its tickets are printed once

#### Scenario: Send fails
- **WHEN** sending fails because there is no connection
- **THEN** the draft order stays on the screen unchanged so the waiter can send it again

#### Scenario: Pick a table from the list
- **WHEN** a waiter picks table "12" ("Terrace window") from the table list, adds items, and sends
- **THEN** the order is saved with table label "12"

#### Scenario: Manual entry matching a configured table
- **WHEN** a waiter types "12" and table "12" exists
- **THEN** the order is sent exactly as when picking table "12" from the list

#### Scenario: Manual entry without a configured table
- **WHEN** a waiter types "99" and no table "99" exists
- **THEN** the order is sent with table label "99", as without table management

#### Scenario: No tables configured
- **WHEN** `tables` is on and no active tables exist
- **THEN** the waiter sees an empty table list with the manual entry field and can send an order by typing a label

#### Scenario: Counter sale
- **WHEN** `tables` and `customers` are off and a staff member adds 2 × "Croissant" and sends
- **THEN** one order with status `sent` is saved without table label and without customer

#### Scenario: Missing table rejected
- **WHEN** `tables` is on and a send request has no table label
- **THEN** the system rejects it, and the draft stays on the screen

### Requirement: Table picker sheet
Picking a table from the list SHALL close the picker, and a typed label SHALL close it once confirmed. Sending without a table SHALL open the picker; otherwise it SHALL NOT open by itself. Opening and closing it SHALL NOT change the order being built. The entry field SHALL be narrow (10 characters), and a typed label SHALL be matched against all active tables, regardless of the selected group.

#### Scenario: Pick a table and close the picker
- **WHEN** the waiter taps the table line, selects "Row 2", and taps table "3"
- **THEN** the picker closes and the table line shows table "3" with group "Row 2"

#### Scenario: Products first
- **WHEN** the waiter opens the order screen without a table and adds 2 lines
- **THEN** the picker stays closed, the table line asks to choose a table, and the 2 lines are in the order being built

#### Scenario: Send without table opens the picker
- **WHEN** the waiter sends an order with lines but without a table
- **THEN** nothing is sent, the table line shows that a table is missing, the picker opens, and the lines stay

#### Scenario: Type a table
- **WHEN** the waiter opens the picker, types "31", and confirms
- **THEN** the picker closes and the table line shows table "31"

#### Scenario: Type a table of another group
- **WHEN** the group "Row 1" is selected and the waiter types "31", which is a table in "Row 3"
- **THEN** the order is sent for table "31", the same as when picking it from "Row 3"

#### Scenario: Change the table
- **WHEN** table "3" is chosen, the waiter has added 2 lines, taps the table line, and picks table "5"
- **THEN** the app asks whether to take the 2 lines along to table "5" or leave them at table "3", as described in "Ask before moving lines to another table"
