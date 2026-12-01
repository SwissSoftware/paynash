# Spec Delta

## ADDED Requirements

### Requirement: Direct printing only in the restaurant network
Only an installation that runs in the restaurant's network SHALL send tickets, receipts and test prints to printer addresses, check printer status, and search networks for printers. A hosted installation SHALL do none of these: it SHALL keep tickets and receipts queued, and SHALL tell admins that printing needs a device in the restaurant. Printer configuration and routing SHALL work the same in both.

#### Scenario: Order on a hosted installation
- **WHEN** a waiter sends an order with food lines on a hosted installation
- **THEN** the order is saved, its kitchen ticket stays queued, and the hosted server sends nothing to the printer's address

#### Scenario: Test print on a hosted installation
- **WHEN** an admin of a hosted installation triggers a test print
- **THEN** nothing is sent to the printer, and the admin sees that printing needs a device in the restaurant

#### Scenario: Printer search on a hosted installation
- **WHEN** an admin of a hosted installation starts the printer search
- **THEN** no network is searched, and the admin sees that the search is only available on a device in the restaurant

#### Scenario: On-site installation unchanged
- **WHEN** a waiter sends an order on an installation in the restaurant's network
- **THEN** the server prints the tickets on the printers as before
