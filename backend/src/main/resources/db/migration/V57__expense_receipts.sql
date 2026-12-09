ALTER TABLE expenses ADD COLUMN receipt_bytes INTEGER NOT NULL DEFAULT 0 CHECK (receipt_bytes>=0);
CREATE TABLE expense_receipts(expense_id BIGINT PRIMARY KEY REFERENCES expenses(id) ON DELETE CASCADE, image_bytes BYTEA NOT NULL);
