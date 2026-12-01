# Spec Delta

## MODIFIED Requirements

### Requirement: Receipt content
A receipt SHALL contain the full invoice content in a layout for 80 mm paper: business details, invoice number and date, customer, lines with quantity, name, and amount, total, and the VAT breakdown and UID if the invoice has VAT. If the invoice was issued with a logo and with "Logo on receipts" on, the receipt SHALL start with the logo in black and white, centered and at most the printable width, above the business details. After printing, the paper SHALL be cut.

#### Scenario: Receipt with VAT
- **WHEN** the receipt of an invoice with VAT is printed
- **THEN** it shows the UID and the gross, net, and VAT amounts per rate below the total

#### Scenario: Receipt with logo
- **WHEN** an invoice is issued while a logo is set and "Logo on receipts" is on
- **THEN** its receipt prints the logo in black and white above the business name

#### Scenario: Receipt without logo by default
- **WHEN** an invoice is issued while a logo is set and "Logo on receipts" is off
- **THEN** its receipt prints no logo

#### Scenario: Copy keeps the logo choice
- **WHEN** an invoice was issued with "Logo on receipts" on, an admin then turns it off, and a staff member prints a copy
- **THEN** the copy prints the logo, marked "KOPIE"

## ADDED Requirements

### Requirement: Logo on production tickets
While a logo is set and "Logo on tickets" is on, each new production ticket and STORNO ticket SHALL print the logo in black and white, centered and at most the printable width, directly below the ticket number. Whether a ticket has the logo SHALL be decided when the ticket is created; a reprint or a ticket moved to another printer SHALL print the same as the original.

#### Scenario: Kitchen ticket with logo
- **WHEN** a logo is set, "Logo on tickets" is on, and an order with 1 × "Margherita" is sent
- **THEN** the kitchen ticket prints "KITCHEN 0142", then the logo, then the order content

#### Scenario: Off by default
- **WHEN** a logo is set, "Logo on receipts" is on, "Logo on tickets" is off, and an order with 1 × "Margherita" is sent
- **THEN** the kitchen ticket prints without a logo

#### Scenario: STORNO ticket
- **WHEN** "Logo on tickets" is on and a sent "Beer" line is cancelled
- **THEN** the bar's STORNO ticket prints the logo below its ticket number

#### Scenario: Reprint keeps the original
- **WHEN** a ticket was printed with the logo, an admin then turns "Logo on tickets" off, and a waiter reprints the ticket
- **THEN** the reprint is marked "REPRINT" and prints the logo

#### Scenario: Ticket waiting while setting changes
- **WHEN** a ticket is created without a logo while the printer is out of paper, and "Logo on tickets" is turned on before the paper is replaced
- **THEN** the ticket prints without the logo

### Requirement: Logo on test prints
A test print SHALL print the logo when a logo is set and "Logo on tickets" or "Logo on receipts" is on, so admins can check the print quality. Otherwise it SHALL print without a logo.

#### Scenario: Check logo quality
- **WHEN** a logo is set, "Logo on tickets" is on, and an admin sends a test print to "Bar"
- **THEN** "Bar" prints the test ticket with the logo
