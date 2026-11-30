# table-management Specification

## Purpose
Lets the admin keep a list of the restaurant's real tables, each with a number and an optional name, so that waiters can pick a table when taking an order instead of typing it.

## Requirements

### Requirement: Admin manages tables
An admin SHALL be able to create and edit tables. Each table SHALL have a number of 1 to 10 letters or digits and an optional name of at most 60 characters. Numbers SHALL be stored upper-case, in the same form as order table labels. Changing a table's number or name SHALL NOT change orders already sent.

#### Scenario: Create a table with a name
- **WHEN** an admin creates a table with number "12" and name "Terrace window"
- **THEN** the table is saved as active and appears in the admin table list with number "12" and name "Terrace window"

#### Scenario: Create a table without a name
- **WHEN** an admin creates a table with number "t5" and no name
- **THEN** the table is saved with number "T5" and no name

#### Scenario: Invalid number rejected
- **WHEN** an admin saves a table with an empty number, a number longer than 10 characters, or a number containing characters other than letters and digits
- **THEN** the system rejects it with a validation error on the number field

#### Scenario: Rename a table
- **WHEN** an admin changes the name of table "12" from "Terrace window" to "Terrace corner"
- **THEN** the admin list and the waiter list both show the new name

#### Scenario: Renumbering keeps sent orders
- **WHEN** orders were sent for table "12" and an admin changes the table's number to "14"
- **THEN** the waiter list shows "14", and the orders already sent still show table "12" in the order history and the CSV export

### Requirement: Unique table numbers
Table numbers SHALL be unique, ignoring case. Deactivated tables also count.

#### Scenario: Duplicate number rejected
- **WHEN** table "12" exists and an admin creates or renumbers another table to "12"
- **THEN** the system rejects it with a validation error saying the number is already in use

#### Scenario: Duplicate number with different case rejected
- **WHEN** table "T5" exists and an admin creates a table with number "t5"
- **THEN** the system rejects it as a duplicate

### Requirement: Deactivate and reactivate tables
An admin SHALL be able to deactivate a table and reactivate it later. Deactivated tables SHALL NOT appear in the waiter's table list but SHALL stay in the admin list, marked as inactive.

#### Scenario: Deactivated table hidden from waiters
- **WHEN** an admin deactivates table "T1"
- **THEN** "T1" no longer appears in the waiter's table list and is shown as inactive in the admin list

#### Scenario: Reactivate a table
- **WHEN** an admin reactivates table "T1"
- **THEN** "T1" appears in the waiter's table list again

### Requirement: Delete tables
An admin SHALL be able to delete a table permanently, and SHALL be able to select several tables, also all tables of a group at once, and delete them together after one confirmation. Deleting several tables SHALL delete all of them or none. Tables that no longer exist SHALL be skipped. Deleting a table SHALL NOT change orders already sent, their tickets, or the CSV export, which keep the table number they were sent with.

#### Scenario: Delete a table
- **WHEN** an admin deletes table "8"
- **THEN** the table disappears from the admin and waiter lists, and its number can be used for a new table

#### Scenario: Past orders keep their table
- **WHEN** orders were sent for table "8" and an admin deletes it
- **THEN** those orders still show table "8" in the order history and the CSV export

#### Scenario: Delete several tables
- **WHEN** an admin selects tables "3", "7", and "T1", and confirms deleting 3 tables
- **THEN** all three tables disappear from the admin and waiter lists, and all other tables stay

#### Scenario: Select all tables of a group
- **WHEN** the group "Terrace" has tables "T1", "T2", "T3" and the admin selects the group's checkbox
- **THEN** "T1", "T2", and "T3" are selected, and deleting them leaves the group "Terrace" empty but still existing

#### Scenario: Cancel deleting several tables
- **WHEN** an admin selects 3 tables and cancels the confirmation
- **THEN** no table is deleted

#### Scenario: A selected table was already deleted
- **WHEN** an admin deletes tables "3" and "7", and table "7" was deleted meanwhile by another admin
- **THEN** table "3" is deleted and no error is shown

#### Scenario: Nothing selected
- **WHEN** a request to delete several tables contains no table
- **THEN** the system rejects it with a validation error and nothing changes

### Requirement: Waiter table list
A logged-in waiter or admin SHALL be able to fetch the list of active tables, sorted by number with numbers compared numerically where possible ("2" before "10"). Each entry SHALL show the number, the name if set, and the group if set. The list SHALL also return the table groups in the order set by the admin.

#### Scenario: List shows active tables in order
- **WHEN** active tables "10", "2", and "T1" exist and table "3" is inactive
- **THEN** the waiter sees "2", "10", "T1" in that order, and "3" is not listed

#### Scenario: List shows groups
- **WHEN** groups "Row 1" and "Terrace" exist in that order, table "2" is in "Row 1", and table "T1" has no group
- **THEN** the waiter receives the groups "Row 1", "Terrace" in that order, table "2" with group "Row 1", and table "T1" without group

### Requirement: Table administration access
Only admins SHALL be able to create, edit, deactivate, reactivate, or delete tables and table groups. Waiters SHALL only be able to read the active table list and the groups.

#### Scenario: Waiter cannot change tables
- **WHEN** a waiter tries to create, edit, or delete a table
- **THEN** the system rejects the request with 403 Forbidden and nothing changes

#### Scenario: Waiter cannot delete several tables
- **WHEN** a waiter tries to delete several tables at once
- **THEN** the system rejects the request with 403 Forbidden and nothing changes

#### Scenario: Waiter cannot change table groups
- **WHEN** a waiter tries to create, rename, reorder, or delete a table group
- **THEN** the system rejects the request with 403 Forbidden and nothing changes

#### Scenario: Not logged in
- **WHEN** a request for the table list has no valid session
- **THEN** the system rejects it with 401 Unauthorized

### Requirement: Admin manages table groups
An admin SHALL be able to create, rename, reorder, and delete table groups, such as rows or areas of the restaurant. Each group SHALL have a name of 1 to 60 characters, unique ignoring case. Groups SHALL be kept in an order set by the admin. Deleting a group SHALL keep its tables, which then have no group.

#### Scenario: Create a group
- **WHEN** an admin creates the group "Row 1"
- **THEN** the group is saved and appears last in the admin group list

#### Scenario: Duplicate group name rejected
- **WHEN** the group "Terrace" exists and an admin creates or renames another group to "terrace"
- **THEN** the system rejects it with a validation error on the name field

#### Scenario: Empty or too long name rejected
- **WHEN** an admin saves a group with an empty name or a name longer than 60 characters
- **THEN** the system rejects it with a validation error on the name field

#### Scenario: Rename a group
- **WHEN** an admin renames the group "Row 1" to "Window row"
- **THEN** the admin list and the waiter list both show "Window row", and its tables stay in it

#### Scenario: Reorder groups
- **WHEN** groups "Row 1", "Row 2", "Terrace" exist and an admin moves "Terrace" to the first position
- **THEN** the admin list and the waiter list show "Terrace", "Row 1", "Row 2"

#### Scenario: Delete a group with tables
- **WHEN** an admin deletes the group "Terrace" containing tables "T1" and "T2"
- **THEN** the group disappears, and "T1" and "T2" still exist without a group

### Requirement: Assign tables to a group
An admin SHALL be able to set or clear the group of a table when creating or editing it. A table SHALL belong to at most one group. The admin table list SHALL show each table's group.

#### Scenario: Create a table in a group
- **WHEN** an admin creates table "12" in the group "Row 1"
- **THEN** table "12" is listed with group "Row 1" in the admin list and the waiter list

#### Scenario: Move a table to another group
- **WHEN** table "12" is in "Row 1" and an admin changes its group to "Row 2"
- **THEN** table "12" belongs only to "Row 2"

#### Scenario: Remove a table from its group
- **WHEN** an admin clears the group of table "12"
- **THEN** table "12" has no group

#### Scenario: Unknown group rejected
- **WHEN** an admin saves a table with a group that does not exist
- **THEN** the system rejects it with a validation error on the group field and nothing changes

### Requirement: Admin table list grouped by group
The admin table list SHALL show the tables under their group: one section per group in the order set by the admin, each with its tables in natural number order, followed by a "No group" section with the tables without group. Groups without tables SHALL still be shown. The "No group" section SHALL be shown only when it has tables. Inactive tables SHALL be shown in their group, marked as inactive.

#### Scenario: Tables under their groups
- **WHEN** groups "Row 1" and "Row 2" exist in that order, tables "1" and "2" are in "Row 1", table "3" is in "Row 2", and table "T1" has no group
- **THEN** the admin sees "Row 1" with "1", "2", then "Row 2" with "3", then "No group" with "T1"

#### Scenario: Empty group shown
- **WHEN** the group "Terrace" has no tables
- **THEN** the admin still sees the section "Terrace", marked as having no tables, and can rename, move, or delete it

#### Scenario: Reordering groups moves their tables
- **WHEN** an admin moves "Row 2" above "Row 1"
- **THEN** the section "Row 2" with its tables is shown before "Row 1"

#### Scenario: Moving a table to another group
- **WHEN** an admin changes the group of table "3" from "Row 2" to "Row 1"
- **THEN** table "3" is shown in the section "Row 1" after reloading the list
