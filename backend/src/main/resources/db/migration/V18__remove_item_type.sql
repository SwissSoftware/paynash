-- Menu items no longer have a type (change remove-item-type, design D1). Printing follows the category since V15,
-- so the type is dropped from items and order lines. Any item may now have a duration; its 5 to 600 range check stays.

ALTER TABLE menu_item
    DROP CONSTRAINT menu_item_duration_service_check,
    DROP CONSTRAINT menu_item_type_check,
    DROP COLUMN type;

ALTER TABLE order_line
    DROP CONSTRAINT order_line_type_snapshot_check,
    DROP COLUMN type_snapshot;
