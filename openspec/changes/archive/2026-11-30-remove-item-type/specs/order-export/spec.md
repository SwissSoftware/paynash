## MODIFIED Requirements

### Requirement: CSV layout
The export SHALL have one row per order line, with these columns in this order: `order_id`, `table`, `waiter`, `sent_at`, `order_status`, `item_name`, `category`, `quantity`, `unit_price`, `line_total`, `line_status`, `note`. Timestamps SHALL be ISO 8601 in local time with offset. Amounts SHALL use a dot as the decimal separator with two decimals.

#### Scenario: Row content
- **WHEN** a sent order for table "12" contains 2 × "Cola" at 4.50 in category "Soft drinks"
- **THEN** the CSV contains a row with `table` 12, `item_name` Cola, `category` Soft drinks, `quantity` 2, `unit_price` 4.50, and `line_total` 9.00, and the header has no `item_type` column

#### Scenario: Cancelled line
- **WHEN** an exported order contains a cancelled line
- **THEN** the row appears with `line_status` cancelled and `line_total` 0.00
