## MODIFIED Requirements

### Requirement: Item images
Admins SHALL be able to upload, replace, and remove one image per item. Accepted formats are JPEG, PNG, and WebP up to 5 MB. The system SHALL store a resized version for display, and the waiter app SHALL show it as the item's tile.

#### Scenario: Upload image
- **WHEN** an admin uploads a 2 MB JPEG for "Margherita"
- **THEN** the image is stored, and the waiter app shows it on the "Margherita" tile

#### Scenario: Unsupported file rejected
- **WHEN** an admin uploads a PDF or a file larger than 5 MB
- **THEN** the system rejects it with a clear error, and the existing image stays unchanged

#### Scenario: Item without image
- **WHEN** an item has no image
- **THEN** the waiter app shows a neutral placeholder tile with the item name, which looks the same for every item

### Requirement: Waiter menu view
The waiter app SHALL show active items grouped by category, ordered by display order, with image, name, and price. Tiles SHALL NOT show a type badge; the image identifies the item. Each tile's border SHALL have the colour of its category, picked automatically from a fixed palette by the category's position in the menu, so the same category has the same colour with or without a filter. Users SHALL be able to filter by category.

#### Scenario: Browse by category
- **WHEN** a waiter selects the category "Pizzas"
- **THEN** only the active items in "Pizzas" are shown as image tiles with name and price

#### Scenario: No type badge
- **WHEN** a waiter views the tiles "Cola" and "Margherita"
- **THEN** both tiles show image, name, and price, and no food or drink badge

#### Scenario: Border colour per category
- **WHEN** a waiter views "All", and "Cola" and "Fanta" are in "Soft drinks" and "Margherita" is in "Pizza"
- **THEN** "Cola" and "Fanta" have the same border colour, "Margherita" has a different one, and filtering by "Pizza" keeps the colour of "Margherita"

### Requirement: Item duration
Any item MAY have a duration. The duration SHALL be a whole number of minutes from 5 to 600. It SHALL be shown on the item's tile and SHALL NOT affect prices or invoices. An item without a duration SHALL show no duration.

#### Scenario: Invalid duration rejected
- **WHEN** an admin saves an item with a duration of 0 or 900 minutes
- **THEN** the system rejects it with a validation error

#### Scenario: Duration on the tile
- **WHEN** staff open the order screen and "Facial" has a duration of 60 minutes
- **THEN** the tile shows "Facial", "120.00", and "60 min"

#### Scenario: Duration on any item
- **WHEN** an admin gives the item "Brunch buffet" in category "Food" a duration of 90 minutes
- **THEN** the duration is saved and the tile shows "90 min"

## ADDED Requirements

### Requirement: Admin manages items
Admins SHALL create and edit menu items. Each item has a name (required, at most 80 characters), a category, a price in CHF with exactly two decimals and a value of at least 0.00, a VAT rate, an optional short description, an optional duration in minutes, a display order, and an active flag. Items have no type: food, drinks, and services are all plain items, told apart only by their category, name, and image. They MAY be mixed in one menu, independent of the enabled features.

#### Scenario: Create a drink item
- **WHEN** an admin creates an item "Espresso" in category "Hot drinks" with price 4.50
- **THEN** the item is stored and appears in the waiter app under "Hot drinks"

#### Scenario: Invalid price rejected
- **WHEN** an admin saves an item with a negative price or more than two decimals
- **THEN** the system rejects it with a validation error

#### Scenario: No type asked
- **WHEN** an admin opens the dialog to create an item
- **THEN** the dialog asks for no type, and the item is saved with name, category, and price alone

#### Scenario: Create a service
- **WHEN** an admin creates the item "Facial" in category "Face" with price 120.00 and a duration of 60 minutes
- **THEN** the item is stored and appears in the order screen under "Face"

#### Scenario: Hair salon with drinks
- **WHEN** an admin creates the item "Haircut" in category "Hair" and the item "Espresso" in category "Drinks"
- **THEN** both are stored, and both appear in the order screen

## RENAMED Requirements

- FROM: `### Requirement: Service duration`
- TO: `### Requirement: Item duration`

## REMOVED Requirements

### Requirement: Admin manages menu items
**Reason**: Items no longer have a type, and the "Missing type rejected" rule only existed for the old type-based printer routing.
**Migration**: Replaced by "Admin manages items", which has the same fields without the type and an optional duration for every item.

### Requirement: Service placeholder tile
**Reason**: Services are no longer a distinct kind of item, so there is no service icon to show.
**Migration**: Every item without an image uses the neutral placeholder from "Item images".
