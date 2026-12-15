-- Whether the daily, weekly and monthly emails carry an AI "What happened" paragraph.
ALTER TABLE email_settings
    ADD COLUMN what_happened BOOLEAN NOT NULL DEFAULT FALSE;
