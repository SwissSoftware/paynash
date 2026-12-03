# venue-mode Specification

## Purpose
Lets one installation run either as an event/restaurant or as a beauty salon, and holds the business details that salon invoices need, so the same system serves both target groups without mixing their data.

## Requirements

### Requirement: Business details
Admins SHALL maintain the business details: business name (required, at most 80 characters), street, postal code, and city (all required while `invoices` is on), and optional phone, email, website, and bank details (IBAN and account holder). The IBAN SHALL be a valid Swiss or Liechtenstein IBAN.

#### Scenario: Save business details
- **WHEN** an admin saves the name "Kosmetik Aurora", address "Bahnhofstrasse 1, 3000 Bern", and phone "031 123 45 67"
- **THEN** the details are stored and used on new invoices

#### Scenario: Invalid IBAN rejected
- **WHEN** an admin saves the IBAN "CH00 1234"
- **THEN** the system rejects it with a validation error

### Requirement: VAT setting
Admins SHALL be able to turn VAT on or off. Turning it on SHALL require a VAT number (UID) in the format "CHE-123.456.789 MWST" with a valid check digit. The setting SHALL apply only to invoices issued after the change.

#### Scenario: Turn VAT on
- **WHEN** an admin turns VAT on with the UID "CHE-116.281.710 MWST"
- **THEN** the setting is stored, and invoices issued from now on show the VAT breakdown

#### Scenario: VAT without UID rejected
- **WHEN** an admin turns VAT on without a UID or with an invalid UID
- **THEN** the system rejects it with a validation error, and VAT stays off

#### Scenario: Existing invoices unchanged
- **WHEN** VAT is turned on after invoice "2026-0012" was issued without VAT
- **THEN** invoice "2026-0012" is still shown, printed, and exported without VAT

### Requirement: Invoicing needs business details
While `invoices` is on, the system SHALL reject issuing an invoice while the required business details are missing, and SHALL tell the user which details are missing.

#### Scenario: Missing address
- **WHEN** staff try to issue an invoice and the business address is not set
- **THEN** the system rejects it with "business address missing, ask an admin to complete the settings"

### Requirement: Company logo
Admins SHALL be able to upload a company logo as part of the business details, replace it, and remove it. The logo SHALL be a PNG, JPEG, or WebP image of at most 5 MB. Other files SHALL be rejected with a validation error, and the current logo SHALL stay unchanged. The logo SHALL apply only to invoices issued after the change. Staff SHALL NOT be able to change the logo.

#### Scenario: Upload logo
- **WHEN** an admin uploads the PNG "aurora-logo.png" of 1.2 MB
- **THEN** the logo is stored, the settings show a preview of it, and invoices issued from now on show it

#### Scenario: Replace logo
- **WHEN** an admin uploads a new logo while a logo is already set
- **THEN** the new logo replaces the old one for invoices issued from now on

#### Scenario: Remove logo
- **WHEN** an admin removes the logo
- **THEN** no logo is set, and invoices issued from now on show no logo

#### Scenario: Wrong file type rejected
- **WHEN** an admin uploads a PDF or an SVG file as logo
- **THEN** the system rejects it with "Only JPEG, PNG and WebP images are accepted", and the current logo is unchanged

#### Scenario: File too large
- **WHEN** an admin uploads an image of 7 MB as logo
- **THEN** the system rejects it with "Image must be at most 5 MB", and the current logo is unchanged

#### Scenario: Staff cannot upload
- **WHEN** a staff member tries to upload or remove the logo
- **THEN** the system rejects the request as forbidden

### Requirement: Logo on receipts setting
Admins SHALL be able to turn "Logo on receipts" on or off. It SHALL be off by default and SHALL apply only to invoices issued after the change. While no logo is set, the setting SHALL have no effect. The setting SHALL be shown only while `invoices` is on.

#### Scenario: Default off
- **WHEN** an admin uploads a logo and does not change "Logo on receipts"
- **THEN** the A4 PDF of new invoices shows the logo, and their receipts do not

#### Scenario: Turn it on
- **WHEN** an admin turns "Logo on receipts" on while a logo is set
- **THEN** receipts of invoices issued from now on print the logo

#### Scenario: On without logo
- **WHEN** "Logo on receipts" is on and no logo is set
- **THEN** receipts are printed without a logo and without an error

### Requirement: Logo on tickets setting
Admins SHALL be able to turn "Logo on tickets" on or off. It SHALL be off by default, SHALL be available with any features, and SHALL be independent of "Logo on receipts". It SHALL apply only to production and STORNO tickets created after the change. While no logo is set, the setting SHALL have no effect.

#### Scenario: Default off
- **WHEN** an admin of a restaurant uploads a logo and does not change "Logo on tickets"
- **THEN** kitchen and bar tickets print without the logo

#### Scenario: Turn it on
- **WHEN** an admin turns "Logo on tickets" on while a logo is set
- **THEN** kitchen and bar tickets of orders sent from now on print the logo

#### Scenario: Restaurant without invoices
- **WHEN** `invoices` is off and an admin opens the settings
- **THEN** the "Logo on tickets" switch is shown, and "Logo on receipts" is not

#### Scenario: Independent settings
- **WHEN** "Logo on receipts" is on and "Logo on tickets" is off
- **THEN** invoice receipts print the logo, and kitchen and bar tickets do not
