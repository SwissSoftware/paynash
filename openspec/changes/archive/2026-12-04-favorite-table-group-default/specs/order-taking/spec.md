# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
