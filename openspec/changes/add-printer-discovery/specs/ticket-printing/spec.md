# Spec Delta

## ADDED Requirements

### Requirement: Find printers in the network
An admin SHALL be able to search the local network for Epson printers from the printer configuration. The result SHALL show each printer found with its address and state: ready, ePOS-Print off, or already added with the name of the configured printer. A ready printer SHALL be addable with its address filled in. Other devices SHALL NOT be listed. The search SHALL print nothing, and only admins SHALL be able to start it.

#### Scenario: Add a found printer
- **WHEN** an Epson printer with ePOS-Print enabled is at 192.168.1.115, the admin's phone is at 192.168.1.23, and the admin starts a search
- **THEN** the result shows network 192.168.1.x and 192.168.1.115 as ready, and adding it opens the printer form with address 192.168.1.115 and device ID `local_printer`

#### Scenario: Printer with ePOS-Print off
- **WHEN** an Epson printer at 192.168.1.77 has ePOS-Print disabled and the admin searches
- **THEN** 192.168.1.77 is shown as "ePOS-Print off" with a link to its web configuration, and it cannot be added from the result

#### Scenario: Already configured printer
- **WHEN** the printer "Bar" at 192.168.1.50 is configured and the admin searches
- **THEN** 192.168.1.50 is shown as already added as "Bar"

#### Scenario: Other devices are not listed
- **WHEN** a router and a laptop with web servers are in the network
- **THEN** they are not shown in the result

#### Scenario: Nothing is printed
- **WHEN** the admin searches a network with two ready printers
- **THEN** neither printer prints anything

#### Scenario: Only admins search
- **WHEN** a waiter tries to start a search
- **THEN** the system rejects the request with 403 Forbidden and searches nothing

### Requirement: Network searched for printers
By default the printer search SHALL cover the private /24 network of the admin's device. The admin SHALL be able to choose another private /24 network instead. The result SHALL name the network searched.

#### Scenario: Another network
- **WHEN** the admin enters the network 10.0.5 and searches
- **THEN** the system searches 10.0.5.1 to 10.0.5.254 and shows that network in the result

#### Scenario: Public or invalid network rejected
- **WHEN** the admin enters a network that is not private, such as 8.8.8, or is not a /24 network
- **THEN** the system rejects it with a validation error and searches nothing

#### Scenario: Network of the admin's device unknown
- **WHEN** the admin's device has no private address the server can see and no network is entered
- **THEN** the system asks for the network instead of searching
