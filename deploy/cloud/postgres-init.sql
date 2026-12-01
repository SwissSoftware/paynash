-- Only the superuser may connect to the default databases; each business's role may connect to its own
-- database only (tenant.sh create revokes PUBLIC's connect right on every new database).
REVOKE CONNECT ON DATABASE postgres FROM PUBLIC;
REVOKE CONNECT ON DATABASE template1 FROM PUBLIC;
