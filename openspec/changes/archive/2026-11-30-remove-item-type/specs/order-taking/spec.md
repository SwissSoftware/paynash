## MODIFIED Requirements

### Requirement: Order lines with food and drinks
An order SHALL contain any mix of items, such as food, drinks, and services. Each line references an active menu item and has a quantity from 1 to 99, an optional note of at most 140 characters (e.g. "no onions"), and the item's name, unit price, and VAT rate at the time it was sent. Lines SHALL NOT store or show an item type. Before sending, lines can be added, changed, and removed freely.

#### Scenario: Add mixed items
- **WHEN** a waiter adds 2 × "Cola" and 1 × "Margherita" with the note "extra spicy"
- **THEN** the draft order shows both lines, with the note on the pizza and a correct running total

#### Scenario: Service and drink in one order
- **WHEN** a staff member adds 1 × "Haircut" and 1 × "Espresso" and confirms
- **THEN** both lines are saved in one order

#### Scenario: Two services with a note
- **WHEN** a staff member adds 1 × "Facial" with the note "sensitive skin" and 2 × "Eyebrow tint"
- **THEN** the draft shows both lines, the note, and the running total

#### Scenario: Inactive item rejected
- **WHEN** an order is sent that contains an item which was deactivated in the meantime
- **THEN** the system rejects the whole order and names the inactive items, nothing is printed, and the app refreshes the menu and keeps the other lines in the draft

#### Scenario: Deleted item rejected
- **WHEN** an order is sent that contains an item which was deleted in the meantime
- **THEN** the system rejects the whole order as for an inactive item, nothing is saved or printed, and the app removes the deleted item's lines, refreshes the menu, and keeps the other lines in the draft

## REMOVED Requirements

### Requirement: Service lines
**Reason**: Without item types, a service is a plain item, so service lines follow the same rules as all other lines.
**Migration**: Covered by "Order lines with food and drinks", which now includes the service scenarios and the VAT rate snapshot.
