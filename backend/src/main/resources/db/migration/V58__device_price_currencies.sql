-- Existing prices, accounting and ticket snapshots remain in TRY.
ALTER TABLE commercial_devices
    ADD COLUMN buying_currency varchar(3),
    ADD COLUMN buying_amount numeric(12,2),
    ADD COLUMN buying_rate numeric(12,6),
    ADD CONSTRAINT ck_commercial_devices_buying_fx CHECK (
        (buying_currency IS NULL AND buying_amount IS NULL AND buying_rate IS NULL)
        OR (buying_currency IS NOT NULL AND buying_currency IN ('USD','EUR','GBP')
            AND buying_amount IS NOT NULL AND buying_amount >= 0
            AND buying_rate IS NOT NULL AND buying_rate > 0
            AND buying_price = round(buying_amount * buying_rate, 2))
    );

ALTER TABLE commercial_devices
    ADD COLUMN selling_currency varchar(3),
    ADD COLUMN selling_amount numeric(12,2),
    ADD COLUMN selling_rate numeric(12,6),
    ADD CONSTRAINT ck_commercial_devices_selling_fx CHECK (
        (selling_currency IS NULL AND selling_amount IS NULL AND selling_rate IS NULL)
        OR (selling_currency IS NOT NULL AND selling_currency IN ('USD','EUR','GBP')
            AND selling_amount IS NOT NULL AND selling_amount >= 0
            AND selling_rate IS NOT NULL AND selling_rate > 0
            AND selling_price = round(selling_amount * selling_rate, 2))
    );

ALTER TABLE proposal_items
    ADD COLUMN unit_currency varchar(3),
    ADD COLUMN unit_amount numeric(12,2),
    ADD COLUMN unit_rate numeric(12,6),
    ADD CONSTRAINT ck_proposal_items_unit_fx CHECK (
        (unit_currency IS NULL AND unit_amount IS NULL AND unit_rate IS NULL)
        OR (unit_currency IS NOT NULL AND unit_currency IN ('USD','EUR','GBP')
            AND unit_amount IS NOT NULL AND unit_amount >= 0
            AND unit_rate IS NOT NULL AND unit_rate > 0
            AND unit_price = round(unit_amount * unit_rate, 2))
    );

ALTER TABLE proposal_items
    ADD COLUMN cost_currency varchar(3),
    ADD COLUMN cost_amount numeric(12,2),
    ADD COLUMN cost_rate numeric(12,6),
    ADD CONSTRAINT ck_proposal_items_cost_fx CHECK (
        (cost_currency IS NULL AND cost_amount IS NULL AND cost_rate IS NULL)
        OR (cost_currency IS NOT NULL AND cost_currency IN ('USD','EUR','GBP')
            AND cost_amount IS NOT NULL AND cost_amount >= 0
            AND cost_rate IS NOT NULL AND cost_rate > 0 AND unit_cost IS NOT NULL
            AND unit_cost = round(cost_amount * cost_rate, 2))
    );
