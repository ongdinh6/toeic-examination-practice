-- Results of the parts already extracted (JSON), so a retried job only redoes what is missing.
ALTER TABLE import_job ADD COLUMN checkpoint TEXT;
