# Spec Delta

## MODIFIED Requirements

### Requirement: Delete printers
An admin SHALL be able to delete a printer after confirming it, also when it has printed tickets. Its category and station assignments SHALL be removed with it. Tickets it printed SHALL keep showing its name. A printer with open tickets SHALL be deleted only after the admin chose to redirect or discard them (see "Open tickets of a deactivated or deleted printer"). Only admins SHALL be able to delete printers.

#### Scenario: Delete a printer added by mistake
- **WHEN** an admin deletes the printer "Test" that never printed a ticket
- **THEN** "Test" disappears from the printer list

#### Scenario: Delete a used printer
- **WHEN** "Bar" printed tickets for table 12 and an admin deletes "Bar"
- **THEN** "Bar" disappears from the printer list, its categories show up as not printed unless another printer has them, and the order history still shows the tickets as printed on "Bar"

#### Scenario: Open tickets block the delete
- **WHEN** "Kitchen" has a pending ticket and an admin deletes "Kitchen" without choosing what happens to its open tickets
- **THEN** the system rejects it, says how many open tickets the printer has, suggests a target printer, and nothing changes

#### Scenario: Reprint a ticket of a deleted printer
- **WHEN** "Bar" was deleted and a waiter reprints a ticket that was printed on "Bar"
- **THEN** the reprint fails with "printer was deleted" and nothing is printed

#### Scenario: Only admins delete printers
- **WHEN** a waiter tries to delete a printer
- **THEN** the system rejects the request with 403 Forbidden and nothing changes

## ADDED Requirements

### Requirement: Inactive printers receive nothing
The system SHALL NOT send tickets or receipts to an inactive printer. A pending ticket whose printer is inactive SHALL be marked failed with "no active printer".

#### Scenario: Pending ticket on a printer deactivated earlier
- **WHEN** "Bar" is inactive and still has a pending ticket from before this rule
- **THEN** the ticket is marked failed with "no active printer", and nothing is sent to the address of "Bar"

### Requirement: Open tickets of a deactivated or deleted printer
When an admin deactivates or deletes a printer that has open tickets (pending, or unclear and not resolved), the system SHALL ask whether to redirect them to another active printer or discard them, and SHALL suggest a target: an active printer with the same address, else one that prints the same categories. Without a choice, the change SHALL be rejected and nothing SHALL change.

#### Scenario: Suggested target with the same address
- **WHEN** "Kitchen old" at 192.168.1.106 has 3 pending tickets, "Kitchen" is active at the same address, and an admin deletes "Kitchen old"
- **THEN** the admin is told that 3 tickets are open, and "Kitchen" is suggested as the target

#### Scenario: Suggested target by categories
- **WHEN** "Bar" has a pending ticket, no other printer has its address, "Bar 2" is active and prints the same categories, and an admin deactivates "Bar"
- **THEN** "Bar 2" is suggested as the target

#### Scenario: No active target
- **WHEN** "Bar" has a pending ticket and no other printer is active
- **THEN** the admin can only discard the open tickets

#### Scenario: Deactivate without open tickets
- **WHEN** an admin deactivates "Bar", which has no open tickets
- **THEN** "Bar" is saved as inactive without asking

### Requirement: Redirect open tickets
Redirecting SHALL move every pending ticket to the target printer, in its original order, with the target's name and next ticket number, and print it there. Unresolved unclear tickets SHALL move to the target unchanged and SHALL NOT be sent: the target's stations show them for "was printed" or "reprint". Lines on redirected tickets SHALL count as routed to the target for cancellation tickets.

#### Scenario: Pending tickets print on the target
- **WHEN** "Kitchen old" has pending tickets "KITCHEN OLD 0003" and "KITCHEN OLD 0004", the last "Kitchen" ticket is "KITCHEN 0016", and an admin deletes "Kitchen old" with "Kitchen" as target
- **THEN** "Kitchen" prints them as "KITCHEN 0017" and "KITCHEN 0018", in that order, and "Kitchen old" is deleted

#### Scenario: Unclear ticket moves without printing
- **WHEN** "Bar old" has an unresolved unclear ticket "BAR OLD 0042" and an admin deletes "Bar old" with "Bar" as target
- **THEN** nothing is printed, the stations of "Bar" show "BAR OLD 0042" as unclear, and "reprint" prints it on "Bar" marked "REPRINT" with the number "BAR OLD 0042"

#### Scenario: Cancellation after redirect
- **WHEN** a "Beer" line was on a ticket redirected from "Bar old" to "Bar", and the line is cancelled
- **THEN** "Bar" prints the STORNO ticket

#### Scenario: Target became unavailable
- **WHEN** an admin chose "Bar" as target, but "Bar" was deactivated or deleted before the request arrived
- **THEN** the system rejects the request and nothing changes

### Requirement: Discard open tickets
Discarding SHALL mark every pending ticket of the printer as failed, with "no active printer" when deactivating and "printer was deleted" when deleting. When deactivating, unresolved unclear tickets SHALL stay with the printer. A printer with unresolved unclear tickets SHALL NOT be deleted by discarding: those need a target or a resolution at the station.

#### Scenario: Discard when deactivating
- **WHEN** an admin deactivates "Bar" with 2 pending tickets and chooses to discard them
- **THEN** both tickets are failed with "no active printer", are shown as failed to waiters and stations, and "Bar" is inactive

#### Scenario: Discard when deleting
- **WHEN** an admin deletes "Bar" with a pending ticket and chooses to discard it
- **THEN** the ticket is failed with "printer was deleted", and "Bar" is deleted

#### Scenario: Unclear ticket blocks discarding on delete
- **WHEN** "Bar" has an unresolved unclear ticket and an admin deletes it choosing to discard
- **THEN** the system rejects it, says that the unclear ticket needs a target printer or a resolution at the station, and nothing changes

### Requirement: Printer address warnings
The printer form SHALL warn, without preventing saving, when the address is an IPv4 address outside the private networks 10.0.0.0/8, 172.16.0.0/12, and 192.168.0.0/16, or when another printer has the same address. Hostnames SHALL NOT get the network warning.

#### Scenario: Typo in the address
- **WHEN** an admin enters the address 192.1.168.106
- **THEN** the form warns that the address is not in a local network, and the admin can still save it

#### Scenario: Address already used
- **WHEN** an admin enters 192.168.1.106 and the inactive printer "Kitchen old" has the same address
- **THEN** the form warns that "Kitchen old" already uses this address

### Requirement: Printer status colors
The printer page SHALL show the status of each active printer, "ready" in green and every other known state except "unknown" in the error color. Inactive printers SHALL show no status.

#### Scenario: Ready printer
- **WHEN** "Kitchen" is active and its last check found it ready
- **THEN** the printer page shows "Status: ready" in green

#### Scenario: Offline printer
- **WHEN** "Bar" is active and offline
- **THEN** the printer page shows "Status: offline" in the error color
