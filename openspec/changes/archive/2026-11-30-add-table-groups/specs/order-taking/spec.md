# Spec Delta

## ADDED Requirements

### Requirement: Pick a table by group
While `tables` is on and at least one group has active tables, the table picker SHALL show a tab per such group, in admin order, plus an "All" tab. The table list SHALL show only the tables of the selected group; "All" SHALL show every active table, ungrouped ones included. After sending, the selected tab SHALL stay. Without such groups, the table picker SHALL show all tables without tabs.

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
- **WHEN** the waiter's favorite is "Row 1", the waiter selects "Row 2", and sends an order for table "3"
- **THEN** the table picker shows "Row 2" when the waiter opens it for the next order

### Requirement: Favorite table group
Each waiter SHALL be able to mark one group as favorite with one tap in the table picker at any time, also while an order is being built. Setting a favorite SHALL select that group and SHALL NOT change the order being built. The favorite SHALL be stored on the device per user. On app start or login, the table picker SHALL open on the favorite, or on "All" when there is none or it is no longer shown.

#### Scenario: Open on the favorite
- **WHEN** a waiter has marked "Row 2" as favorite and starts the app or logs in again
- **THEN** the table picker opens with "Row 2" selected

#### Scenario: Change the favorite during a shift
- **WHEN** a waiter with favorite "Row 2" is moved to "Terrace" and marks "Terrace" as favorite
- **THEN** "Terrace" is selected, and the table picker opens on "Terrace" after the next app start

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
- **WHEN** table "3" is chosen, the waiter has added 2 lines, and taps the table line and picks table "5"
- **THEN** the table line shows table "5" and the 2 lines stay in the order being built
