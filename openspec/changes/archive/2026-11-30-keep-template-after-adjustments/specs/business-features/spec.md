# Spec Delta

## MODIFIED Requirements

### Requirement: Business templates
Admins SHALL be able to apply a business template, which sets the features and the terms in one step: Event (`tables`, `stations`), Restaurant (`tables`, `stations`, `customers`, `invoices`, `sales-report`), Salon (`customers`, `invoices`, `sales-report`, salon terms), and Counter sales (no features). Applying a template SHALL NOT change any other data. Changing features or terms afterwards SHALL keep the applied template. Custom SHALL mean that no template has been applied.

#### Scenario: Set up a café
- **WHEN** an admin applies the template Counter sales
- **THEN** all features are off, and staff sell items without picking a table or customer

#### Scenario: Adjust a template
- **WHEN** an admin applies Salon and then switches on `tables`
- **THEN** both changes are kept, and the installation still shows the template as Salon

#### Scenario: Rename a term after applying a template
- **WHEN** an admin applies Salon and then renames the menu items to "Leistungen"
- **THEN** the new term is kept, and the installation still shows the template as Salon

#### Scenario: Apply the active template again
- **WHEN** an admin of a salon that has switched on `tables` applies Salon again and confirms
- **THEN** the features and terms of Salon are set again, so `tables` is off, and no other data changes

#### Scenario: Custom cannot be applied
- **WHEN** an admin tries to apply the template Custom
- **THEN** the system rejects the request with a validation error

## ADDED Requirements

### Requirement: Active template is visible
The settings SHALL show the active template both as text ("Current: <template>") and by marking the matching template in the template selection, so admins see at a glance which template is active. While the template is Custom, the text SHALL read "Current: Custom" and no template SHALL be marked.

#### Scenario: Salon is marked
- **WHEN** an admin opens the settings of an installation with the template Salon
- **THEN** the text reads "Current: Salon", the Salon template is marked as selected, and Event, Restaurant, and Counter sales are not

#### Scenario: Marking follows a newly applied template
- **WHEN** an admin applies Restaurant in an installation with the template Salon and confirms
- **THEN** Restaurant is marked as selected and Salon no longer is

#### Scenario: No template applied yet
- **WHEN** an admin opens the settings of an installation whose template is Custom
- **THEN** the text reads "Current: Custom", and no template is marked as selected
