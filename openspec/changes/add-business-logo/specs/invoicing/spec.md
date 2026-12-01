# Spec Delta

## ADDED Requirements

### Requirement: Logo on invoices
When a company logo is set at the time of issuing, the invoice SHALL keep that logo and the "Logo on receipts" setting as part of its business details. The A4 PDF SHALL show the logo at the top of the first page, next to the business details, scaled to fit a fixed area without distortion. Without a logo, the invoice SHALL look as it does without this feature.

#### Scenario: PDF with logo
- **WHEN** a logo is set and a staff member downloads the PDF of a new invoice
- **THEN** the PDF shows the logo at the top of the first page, together with the business name and address

#### Scenario: PDF without logo
- **WHEN** no logo is set at the time of issuing
- **THEN** the PDF shows the business details without a logo, as before

#### Scenario: Logo changed after issuing
- **WHEN** invoice "2026-0042" was issued with logo A, and an admin then replaces the logo with logo B
- **THEN** the PDF and every receipt copy of "2026-0042" still show logo A, and new invoices show logo B

#### Scenario: Logo removed after issuing
- **WHEN** invoice "2026-0042" was issued with a logo, and an admin then removes the logo
- **THEN** the PDF of "2026-0042" still shows the logo

#### Scenario: Very wide logo
- **WHEN** the logo is 2000 × 200 pixels
- **THEN** the PDF shows it scaled to the width of the logo area, keeping its aspect ratio, and it does not overlap the business details or the address window
