-- An optional entitlement on the business, independent of all payment providers.
-- No UPDATE/backfill: existing businesses must opt in explicitly.
ALTER TABLE companies
    ADD COLUMN patron_started_at timestamptz,
    ADD COLUMN patron_ends_at timestamptz,
    ADD COLUMN patron_source varchar(16),
    ADD COLUMN patron_closed_at timestamptz,
    ADD COLUMN patron_converted_at timestamptz,
    ADD COLUMN patron_converted_plan varchar(16),
    ADD CONSTRAINT valid_patron_trial CHECK (
        (patron_started_at IS NULL AND patron_ends_at IS NULL AND patron_source IS NULL
            AND patron_closed_at IS NULL AND patron_converted_at IS NULL) OR
        (patron_started_at IS NOT NULL AND patron_ends_at IS NOT NULL AND patron_ends_at > patron_started_at
            AND patron_source IS NOT NULL AND patron_source IN ('SELF', 'ADMIN')
            AND (patron_converted_at IS NULL OR patron_converted_at >= patron_started_at))
    ),
    ADD CONSTRAINT valid_patron_conversion CHECK (
        (patron_converted_at IS NULL AND patron_converted_plan IS NULL) OR
        (patron_converted_at IS NOT NULL AND patron_converted_plan IS NOT NULL
            AND patron_converted_plan IN ('USTA', 'PATRON'))
    );
