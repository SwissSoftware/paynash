# Spec Delta

## ADDED Requirements

### Requirement: Pick a table by group
While `tables` is on and at least one group has active tables, the order screen SHALL show a tab per such group, in admin order, plus an "All" tab. The table list SHALL show only the tables of the selected group; "All" SHALL show every active table, ungrouped ones included. After sending, the selected tab SHALL stay. Without such groups, the screen SHALL show all tables without tabs.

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
- **THEN** the order screen shows all active tables without tabs, as before

#### Scenario: Selected group stays after sending
- **WHEN** the waiter's favorite is "Row 1", the waiter selects "Row 2", and sends an order for table "3"
- **THEN** the order screen stays on "Row 2" for the next order

### Requirement: Favorite table group
Each waiter SHALL be able to mark one group as favorite with one tap on the order screen at any time, also while an order is being built. Setting a favorite SHALL select that group and SHALL NOT change the order being built. The favorite SHALL be stored on the device per user. On app start or login, the order screen SHALL open on the favorite, or on "All" when there is none or it is no longer shown.

#### Scenario: Open on the favorite
- **WHEN** a waiter has marked "Row 2" as favorite and starts the app or logs in again
- **THEN** the order screen opens with "Row 2" selected

#### Scenario: Change the favorite during a shift
- **WHEN** a waiter with favorite "Row 2" is moved to "Terrace" and marks "Terrace" as favorite
- **THEN** "Terrace" is selected, and the order screen opens on "Terrace" on the next app start

#### Scenario: Favorite does not change the draft
- **WHEN** a waiter has added 2 lines for table "3" and marks another group as favorite
- **THEN** the 2 lines and table "3" stay in the order being built

#### Scenario: Selecting a group does not change the favorite
- **WHEN** a waiter with favorite "Row 2" selects the tab "Row 4"
- **THEN** the favorite stays "Row 2"

#### Scenario: Favorite per user
- **WHEN** waiter "Anna" has favorite "Row 2" and waiter "Ben" logs in on the same device
- **THEN** the order screen opens for "Ben" on Ben's own favorite, or on "All" if he has none

#### Scenario: Favorite group deleted
- **WHEN** a waiter's favorite group was deleted or has no active tables anymore
- **THEN** the order screen opens on "All"

### Requirement: Compact table entry field
While `tables` is on, the table entry field on the order screen SHALL be narrow (sized for 10 characters) on all screen sizes and SHALL share a row with the group tabs or the table list. A typed table label SHALL be matched against all active tables, regardless of the selected group.

#### Scenario: Type a table of another group
- **WHEN** the group "Row 1" is selected and the waiter types "31", which is a table in "Row 3"
- **THEN** the order is sent for table "31", the same as when picking it from "Row 3"
