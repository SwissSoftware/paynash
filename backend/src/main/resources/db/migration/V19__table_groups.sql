-- Groups of tables such as rows or areas (change add-table-groups, design D1).
-- Deleting a group keeps its tables, which become ungrouped.
CREATE TABLE table_group (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          VARCHAR(60) NOT NULL,
    display_order INTEGER     NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX table_group_name_uq ON table_group (lower(name));

ALTER TABLE dining_table ADD COLUMN group_id BIGINT REFERENCES table_group (id) ON DELETE SET NULL;

CREATE INDEX dining_table_group_idx ON dining_table (group_id);
