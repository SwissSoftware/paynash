# order-taking Specification

## Purpose

Lets waiters record what guests order at a table: food and drink lines with quantities and notes. An order is sent in one go, which prints the kitchen and bar tickets and closes it. Sent orders are kept in an order history.

## Requirements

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

### Requirement: Order lines with food and drinks
An order SHALL contain any mix of items, such as food, drinks, and services. Each line references an active menu item and has a quantity from 1 to 99, an optional note of at most 140 characters (e.g. "no onions"), and the item's name, unit price, and VAT rate at the time it was sent. Lines SHALL NOT store or show an item type. Before sending, lines can be added, changed, and removed freely.

#### Scenario: Add mixed items
- **WHEN** a waiter adds 2 × "Cola" and 1 × "Margherita" with the note "extra spicy"
- **THEN** the draft order shows both lines, with the note on the pizza and a correct running total

#### Scenario: Service and drink in one order
- **WHEN** a staff member adds 1 × "Haircut" and 1 × "Espresso" and confirms
- **THEN** both lines are saved in one order

#### Scenario: Two services with a note
- **WHEN** a staff member adds 1 × "Facial" with the note "sensitive skin" and 2 × "Eyebrow tint"
- **THEN** the draft shows both lines, the note, and the running total

#### Scenario: Inactive item rejected
- **WHEN** an order is sent that contains an item which was deactivated in the meantime
- **THEN** the system rejects the whole order and names the inactive items, nothing is printed, and the app refreshes the menu and keeps the other lines in the draft

#### Scenario: Deleted item rejected
- **WHEN** an order is sent that contains an item which was deleted in the meantime
- **THEN** the system rejects the whole order as for an inactive item, nothing is saved or printed, and the app removes the deleted item's lines, refreshes the menu, and keeps the other lines in the draft

### Requirement: Sent orders are final
A sent order SHALL NOT accept new lines or changes to its lines. The only changes allowed are cancelling lines and voiding the order.

#### Scenario: Add to a sent order
- **WHEN** a request tries to add or change a line of a sent order
- **THEN** the system rejects it

### Requirement: Order total
The order total SHALL be the sum of quantity × unit price over all lines that are not cancelled. It is calculated in CHF with two decimals, without rounding errors.

#### Scenario: Total with cancellation
- **WHEN** an order has 2 × 4.50 and 1 × 18.00, and the 18.00 line is cancelled
- **THEN** the total is 9.00

### Requirement: Cancel sent lines
Admins, and stations with a staff PIN confirmation, SHALL be able to cancel a line of a sent order, with a required reason. The line SHALL stay in the order as cancelled, SHALL NOT count toward the total, and SHALL trigger a cancellation ticket on the printer that received the original line.

#### Scenario: Admin cancels a sent dish
- **WHEN** an admin cancels a sent "Margherita" with the reason "guest changed mind"
- **THEN** the line is marked cancelled, the total drops by its amount, and the kitchen printer prints a cancellation ticket

#### Scenario: Station cancels a drink with a PIN
- **WHEN** at the bar station, waiter "Anna" cancels a sent "Beer" with her PIN and the reason "sold out"
- **THEN** the line is marked cancelled by "Anna" at the bar station, and the bar printer prints a cancellation ticket

#### Scenario: Waiter cannot cancel
- **WHEN** a waiter tries to cancel a line of a sent order from their own device
- **THEN** the system rejects the request as forbidden

### Requirement: Void a sent order
An order SHALL be in exactly one state: `sent` or `voided`. Admins, and stations with a staff PIN confirmation, SHALL be able to void a sent order, with a required reason. Voiding SHALL cancel all of its lines that are not cancelled yet and SHALL print cancellation tickets for them.

#### Scenario: Admin voids an order
- **WHEN** an admin voids a sent order with 1 × "Beer" and 1 × "Margherita" with the reason "wrong table"
- **THEN** the order becomes `voided`, its total is 0.00, and the bar and kitchen printers each print a cancellation ticket

#### Scenario: Station voids an order with a PIN
- **WHEN** at the kitchen station, an active staff member voids a sent order with their PIN and the reason "double order"
- **THEN** the order becomes `voided`, cancellation tickets are printed, and the order records who voided it at which station

#### Scenario: Waiter cannot void
- **WHEN** a waiter tries to void an order from their own device
- **THEN** the system rejects the request as forbidden

### Requirement: Order history
Waiters and admins SHALL see an order history listing the orders sent on a chosen day (default today, in the restaurant's local time), newest first, with table label, waiter name, time sent, total, state, and print status. The print status SHALL distinguish waiting, unclear, and failed tickets. Opening an order SHALL show its lines with their status, and for cancelled lines who cancelled them and at which station. Changes from other devices SHALL appear within 5 seconds while the history is visible.

#### Scenario: Today's orders
- **WHEN** a waiter opens the order history
- **THEN** all orders sent today are listed newest first, with table, waiter, time, total, state, and print status

#### Scenario: Earlier day
- **WHEN** a waiter selects yesterday's date
- **THEN** the orders sent yesterday are listed

#### Scenario: New order from another device
- **WHEN** another waiter sends an order while the history is open
- **THEN** it appears in the list within 5 seconds

#### Scenario: Ticket waiting for paper
- **WHEN** an order's drink ticket waits because the bar printer has no paper
- **THEN** the history shows the order's print status as waiting with "paper end"

### Requirement: PIN confirmation for station cancellations
A cancellation or void from a station SHALL require the username and PIN of an active admin or waiter account. Station accounts SHALL NOT confirm. A wrong PIN SHALL reject the request without any change and SHALL count toward the same brute-force protection as login. The line or order SHALL record the confirming staff member and the station.

#### Scenario: Wrong PIN
- **WHEN** a cancellation at the bar station is confirmed with a wrong PIN
- **THEN** the system rejects it, the line stays sent, and no cancellation ticket is printed

#### Scenario: Deactivated account
- **WHEN** a cancellation is confirmed with the PIN of a deactivated account
- **THEN** the system rejects it

### Requirement: Clear message when sending may have failed
When sending an order fails because of the connection, the app SHALL tell the waiter that the order may or may not have arrived and that sending it again is safe and cannot create a second order.

#### Scenario: Connection lost while sending
- **WHEN** the connection drops while a waiter sends an order
- **THEN** the app shows that sending again is safe, and sending the unchanged draft again results in exactly one order

### Requirement: Confirm an order for a customer
While `customers` is on, staff and admins SHALL be able to pick a customer for an order from the active customers or create one on the spot. While `customers` is on and `tables` is off, every order SHALL have a customer. While both are on, the customer SHALL be optional. While `customers` is off, an order SHALL NOT have a customer.

#### Scenario: Confirm a treatment
- **WHEN** `tables` is off, `customers` is on, and a staff member picks "Laura Meier", adds 1 × "Facial", and confirms
- **THEN** one order with status `sent` is saved for "Laura Meier" with that staff member and time, without table label

#### Scenario: New customer at the counter
- **WHEN** a staff member creates the customer "Sara Keller" from the order screen
- **THEN** "Sara Keller" is stored and selected for the current order

#### Scenario: No customer rejected
- **WHEN** `tables` is off, `customers` is on, and a staff member tries to confirm an order without a customer
- **THEN** the system rejects it, and the draft stays on the screen

#### Scenario: Optional customer at a table
- **WHEN** `tables` and `customers` are on and a waiter sends an order for table "12" without a customer
- **THEN** the order is saved for table "12" without customer

#### Scenario: Inactive customer rejected
- **WHEN** an order is confirmed for a customer who was deactivated in the meantime
- **THEN** the system rejects it, names the customer, and the draft stays on the screen

#### Scenario: Double-tap confirm
- **WHEN** the same confirm request reaches the system twice
- **THEN** only one order is saved

### Requirement: Order history with customers and invoices
While `customers` is on, the order history SHALL show the customer name and number of each order that has a customer, next to its table label if it also has one. While `invoices` is on, it SHALL show the invoice status (`not invoiced`, the invoice number with `open` or `paid`, or cancelled) of every order, with or without a customer, and staff SHALL be able to issue the invoice of a not invoiced order from the history.

#### Scenario: Forgotten invoice
- **WHEN** a staff member opens today's order history and an order of "Laura Meier" is `not invoiced`
- **THEN** the order is shown with that status, and the staff member can issue its invoice from there

#### Scenario: Invoiced order
- **WHEN** an order has the paid invoice "2026-0042"
- **THEN** the history shows "2026-0042" and `paid` for this order

#### Scenario: Restaurant order for a company customer
- **WHEN** an order for table "12" also has the customer "Muster AG" and `invoices` is on
- **THEN** the history shows table "12", "Muster AG", and the invoice status

#### Scenario: Receipt for a table afterwards
- **WHEN** guests at table "7" ask for a receipt after their order without customer was sent
- **THEN** the waiter opens the order in the history and issues its invoice without recipient

### Requirement: Pick a table by group
While `tables` is on and at least one group has active tables, the table picker SHALL show a tab per such group, in admin order, plus an "All" tab. The table list SHALL show only the tables of the selected group; "All" SHALL show every active table, ungrouped ones included. A selected tab SHALL only last while the picker is open; which tab the picker opens on is described in "Favorite table group". Without such groups, the table picker SHALL show all tables without tabs.

#### Scenario: Select a group
- **WHEN** groups "Row 1" (tables "1", "2") and "Row 2" (tables "3", "4") exist and the waiter selects "Row 2"
- **THEN** only tables "3" and "4" are shown

#### Scenario: All shows ungrouped tables
- **WHEN** table "T9" has no group and the waiter selects "All"
- **THEN** "T9" is shown together with all other active tables

#### Scenario: Group without active tables hidden
- **WHEN** the group "Terrace" exists but all its tables are inactive
- **THEN** no "Terrace" tab is shown

#### Scenario: No groups
- **WHEN** no table belongs to a group
- **THEN** the table picker shows all active tables without tabs

#### Scenario: Selected group stays after sending
- **WHEN** the waiter's favorite is "Row 2", "Row 2" is selected, and the waiter sends an order for table "3"
- **THEN** the table picker shows "Row 2" when the waiter opens it for the next order

#### Scenario: Favorite again after sending
- **WHEN** the waiter's favorite is "Row 1", the waiter selects "Row 2", and sends an order for table "3"
- **THEN** the table picker shows "Row 1" when the waiter opens it for the next order

### Requirement: Favorite table group
Each waiter SHALL be able to mark one group as favorite with one tap in the table picker at any time, also while an order is being built. Setting a favorite SHALL select that group and SHALL NOT change the order being built. The favorite SHALL be stored on the device per user. Every time the table picker opens, it SHALL open on the favorite, or on "All" without a shown favorite, unless the chosen table is outside it (see "Picker opens on the chosen table's group").

#### Scenario: Open on the favorite
- **WHEN** a waiter has marked "Row 2" as favorite and starts the app or logs in again
- **THEN** the table picker opens with "Row 2" selected

#### Scenario: New order opens on the favorite
- **WHEN** a waiter with favorite "Row 2" has selected the tab "Row 4" in the picker, closed it without picking a table, and taps "Choose table" again
- **THEN** the table picker opens with "Row 2" selected

#### Scenario: Change the favorite during a shift
- **WHEN** a waiter with favorite "Row 2" is moved to "Terrace" and marks "Terrace" as favorite
- **THEN** "Terrace" is selected, and the table picker opens on "Terrace" for the following orders and after the next app start

#### Scenario: Favorite does not change the draft
- **WHEN** a waiter has added 2 lines for table "3" and marks another group as favorite
- **THEN** the 2 lines and table "3" stay in the order being built

#### Scenario: Selecting a group does not change the favorite
- **WHEN** a waiter with favorite "Row 2" selects the tab "Row 4"
- **THEN** the favorite stays "Row 2"

#### Scenario: Favorite per user
- **WHEN** waiter "Anna" has favorite "Row 2" and waiter "Ben" logs in on the same device
- **THEN** the table picker opens for "Ben" on Ben's own favorite, or on "All" if Ben has none

#### Scenario: Favorite group deleted
- **WHEN** a waiter's favorite group was deleted or has no active tables anymore
- **THEN** the table picker opens on "All"

#### Scenario: No favorite
- **WHEN** a waiter has no favorite, selects the tab "Row 4", and closes the picker without picking a table
- **THEN** the table picker opens on "All" the next time

### Requirement: Chosen table always visible
While `tables` is on, the order screen SHALL show the chosen table in a single line on all screen sizes: its number, and its name and group if set, or a prompt to choose a table. The group tabs, the favorite star, the table entry field, and the table list SHALL be shown only in the table picker, which opens when the waiter taps this line.

#### Scenario: More room for products
- **WHEN** a table is chosen and the picker is closed
- **THEN** the order screen shows only the table line for the table, and no table list or group tabs

#### Scenario: After sending
- **WHEN** an order for table "3" was sent
- **THEN** the table line asks to choose a table and the picker stays closed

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

### Requirement: Picker opens on the chosen table's group
When the order being built already has a table outside the favorite group, the table picker SHALL open on that table's group, or on "All" when the table has no group, so the chosen table is visible. A chosen table in the favorite group, or a typed label that matches no active table, SHALL open the picker on the favorite.

#### Scenario: Chosen table in another group
- **WHEN** a waiter with favorite "Row 1" has picked table "3" in "Row 2" and taps the table line to change it
- **THEN** the table picker opens with "Row 2" selected and table "3" marked as chosen

#### Scenario: Chosen table without group
- **WHEN** a waiter with favorite "Row 1" has picked table "T9", which has no group, and opens the picker
- **THEN** the table picker opens on "All"

#### Scenario: Chosen table in the favorite group
- **WHEN** a waiter with favorite "Row 1" has picked table "2" in "Row 1" and opens the picker
- **THEN** the table picker opens on "Row 1"

#### Scenario: Typed label without a table
- **WHEN** a waiter with favorite "Row 1" has typed table "99", which is not a configured table, and opens the picker
- **THEN** the table picker opens on "Row 1"

#### Scenario: Returning to a parked table
- **WHEN** a waiter with favorite "Row 1" has an open order for table "3" in "Row 2", has switched to table "1", and opens the picker
- **THEN** the table picker opens on "Row 1"
