-- Company logo and the two print switches (change add-business-logo, design D2).
-- logo_ref is the content-hash file name of the logo in the logos directory; files are never deleted (design D4).
ALTER TABLE installation_settings ADD COLUMN logo_ref VARCHAR(40) NULL;
ALTER TABLE installation_settings ADD COLUMN logo_on_receipts BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE installation_settings ADD COLUMN logo_on_tickets BOOLEAN NOT NULL DEFAULT FALSE;
