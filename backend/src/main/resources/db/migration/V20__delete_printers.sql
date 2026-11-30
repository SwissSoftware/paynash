-- Printers can be deleted, also after they printed (change delete-printers).

-- D1: a ticket keeps the name of its printer; the reference is cleared when the printer is deleted.
ALTER TABLE print_job ADD COLUMN printer_name VARCHAR(60);
UPDATE print_job j SET printer_name = p.name FROM printer p WHERE p.id = j.printer_id;
ALTER TABLE print_job DROP CONSTRAINT print_job_printer_id_fkey;
ALTER TABLE print_job ADD CONSTRAINT print_job_printer_id_fkey
    FOREIGN KEY (printer_id) REFERENCES printer (id) ON DELETE SET NULL;

-- D2: a line routed to a deleted printer keeps a row with printer_id NULL, so its STORNO is not lost.
ALTER TABLE order_line_printer DROP CONSTRAINT order_line_printer_pkey;
ALTER TABLE order_line_printer ALTER COLUMN printer_id DROP NOT NULL;
ALTER TABLE order_line_printer DROP CONSTRAINT order_line_printer_printer_id_fkey;
ALTER TABLE order_line_printer ADD CONSTRAINT order_line_printer_printer_id_fkey
    FOREIGN KEY (printer_id) REFERENCES printer (id) ON DELETE SET NULL;
CREATE UNIQUE INDEX order_line_printer_uq ON order_line_printer (order_line_id, printer_id);
CREATE INDEX order_line_printer_line_idx ON order_line_printer (order_line_id);
