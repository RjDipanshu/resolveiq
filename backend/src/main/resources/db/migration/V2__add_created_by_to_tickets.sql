ALTER TABLE tickets
ADD COLUMN IF NOT EXISTS created_by VARCHAR(255) NOT NULL DEFAULT 'unknown@resolveiq.com';
