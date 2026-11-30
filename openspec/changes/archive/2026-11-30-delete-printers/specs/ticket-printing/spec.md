# Spec Delta

## ADDED Requirements

### Requirement: Delete printers
An admin SHALL be able to delete a printer after confirming it, also when it has printed tickets. Its category and station assignments SHALL be removed with it. Tickets it printed SHALL keep showing its name. A printer with tickets that are pending, being printed, or unclear and not resolved SHALL NOT be deleted. Only admins SHALL be able to delete printers.

#### Scenario: Delete a printer added by mistake
- **WHEN** an admin deletes the printer "Test" that never printed a ticket
- **THEN** "Test" disappears from the printer list

#### Scenario: Delete a used printer
- **WHEN** "Bar" printed tickets for table 12 and an admin deletes "Bar"
- **THEN** "Bar" disappears from the printer list, its categories show up as not printed unless another printer has them, and the order history still shows the tickets as printed on "Bar"

#### Scenario: Open tickets block the delete
- **WHEN** "Kitchen" has a pending ticket and an admin deletes "Kitchen"
- **THEN** the system rejects it, says that the printer still has open tickets, and nothing changes

#### Scenario: Reprint a ticket of a deleted printer
- **WHEN** "Bar" was deleted and a waiter reprints a ticket that was printed on "Bar"
- **THEN** the reprint fails with "printer was deleted" and nothing is printed

#### Scenario: Only admins delete printers
- **WHEN** a waiter tries to delete a printer
- **THEN** the system rejects the request with 403 Forbidden and nothing changes

## MODIFIED Requirements

### Requirement: Cancellation tickets
When a sent line is cancelled, including when its order is voided, the system SHALL print a ticket marked clearly as a cancellation ("STORNO") on each printer the line was routed to when it was sent, following the same rules for inactive printers as sent orders. Changing a category's printers later SHALL NOT change where its sent lines are cancelled. If a printer the line was routed to was deleted, the STORNO ticket SHALL go to the printers its category is assigned to at the time of the cancellation instead. The ticket SHALL show the table, the order number, the quantity, the item, and the reason. Voiding an order SHALL create at most one cancellation ticket per printer.

#### Scenario: Cancel drink
- **WHEN** a sent "Beer" line is cancelled
- **THEN** the bar printer prints a STORNO ticket for "1 × Beer" with the table and reason

#### Scenario: Cancel line printed on two printers
- **WHEN** a sent "Margherita" line that was printed on "Kitchen" and "Pass" is cancelled
- **THEN** both "Kitchen" and "Pass" print a STORNO ticket for it

#### Scenario: Assignment changed after sending
- **WHEN** a "Margherita" line was sent while "Pizza" was assigned to "Kitchen", "Pizza" is then moved to "Pass", and the line is cancelled
- **THEN** the STORNO ticket is printed on "Kitchen"

#### Scenario: Cancel a line that was not printed
- **WHEN** a sent line of a category that was assigned to no printer is cancelled
- **THEN** no STORNO ticket is created

#### Scenario: Printer of the line was deleted
- **WHEN** a "Beer" line was printed on "Bar", "Bar" was deleted, "Beer" is now assigned to "Bar 2", and the line is cancelled
- **THEN** "Bar 2" prints the STORNO ticket
