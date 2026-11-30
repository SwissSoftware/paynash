# Spec Delta

## ADDED Requirements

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

## MODIFIED Requirements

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

#### Scenario: Waiter cannot change table groups
- **WHEN** a waiter tries to create, rename, reorder, or delete a table group
- **THEN** the system rejects the request with 403 Forbidden and nothing changes

#### Scenario: Not logged in
- **WHEN** a request for the table list has no valid session
- **THEN** the system rejects it with 401 Unauthorized
