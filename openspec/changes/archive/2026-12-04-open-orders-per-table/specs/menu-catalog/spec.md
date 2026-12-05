# Spec Delta

## ADDED Requirements

### Requirement: Compact coloured tiles without image
In the waiter menu view, an item without an image SHALL get a compact tile, clearly lower than an image tile, filled with a colour from a fixed palette so that items next to each other differ. An item SHALL keep its fill colour with or without a filter. The category border colour SHALL stay. Name and price SHALL stay readable on every fill colour.

#### Scenario: Compact tiles without image
- **WHEN** "Cola", "Fanta", and "Sprite" in "Soft drinks" have no image and "Margherita" has one
- **THEN** the three soft drinks are shown as compact tiles, lower than the "Margherita" tile, so more of them fit on the screen

#### Scenario: Neighbours differ in colour
- **WHEN** "Cola" and "Fanta" are next to each other in "Soft drinks" and have no image
- **THEN** their tiles are filled with different colours, and both keep the "Soft drinks" border colour

#### Scenario: Fill colour stays with a filter
- **WHEN** the waiter switches from "All" to the filter "Soft drinks"
- **THEN** "Fanta" keeps the same fill colour as in "All"

#### Scenario: Readable text on coloured tiles
- **WHEN** a compact tile is filled with any colour of the palette
- **THEN** its name and price are readable with sufficient contrast

#### Scenario: Image cannot be loaded
- **WHEN** an item has an image but it cannot be loaded
- **THEN** the tile keeps the size of an image tile and shows a neutral placeholder in the image area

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
- **THEN** the waiter app shows a compact tile with the item's name and price, filled with a colour, as described in "Compact coloured tiles without image"

### Requirement: Waiter menu view
The waiter app SHALL show active items grouped by category, ordered by display order, with image, name, and price. Tiles SHALL NOT show a type badge; the image identifies the item. Each tile's border SHALL have the colour of its category, picked automatically from a fixed palette by the category's position in the menu, so the same category has the same colour with or without a filter. Users SHALL be able to filter by category.

#### Scenario: Browse by category
- **WHEN** a waiter selects the category "Pizzas"
- **THEN** only the active items in "Pizzas" are shown as tiles with name and price, with image where one was uploaded

#### Scenario: No type badge
- **WHEN** a waiter views the tiles "Cola" and "Margherita"
- **THEN** both tiles show name and price, and no food or drink badge

#### Scenario: Border colour per category
- **WHEN** a waiter views "All", and "Cola" and "Fanta" are in "Soft drinks" and "Margherita" is in "Pizza"
- **THEN** "Cola" and "Fanta" have the same border colour, "Margherita" has a different one, and filtering by "Pizza" keeps the colour of "Margherita"
