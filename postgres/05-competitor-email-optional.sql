-- Safe to execute on existing databases. Retains any saved email addresses.
-- PostgreSQL initialization scripts only run automatically on new database volumes.
ALTER TABLE competitor_registrations ALTER COLUMN email DROP NOT NULL;
ALTER TABLE competitor_registrations DROP CONSTRAINT IF EXISTS competitor_email_not_blank;
