-- Additive compatibility fix: keep legacy documents verbatim and allow the full Worker UUID.
-- Widening varchar preserves values, nullability, unique keys and existing confirmed snapshots.
ALTER TABLE vendor_shift_closes
    ALTER COLUMN vendor_document TYPE VARCHAR(36);

ALTER TABLE incentive_additive_sale
    ALTER COLUMN vendor_document TYPE VARCHAR(36);
