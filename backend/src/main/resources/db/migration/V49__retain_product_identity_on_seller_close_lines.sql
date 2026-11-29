-- New closes can retain the catalog identity observed at registration time.
-- Historical lines stay unchanged: a current SKU lookup cannot prove their historical product identity.
-- No cross-module foreign key and no backfill from mutable catalog data.
ALTER TABLE vendor_close_products ADD COLUMN product_id BIGINT;
ALTER TABLE vendor_close_products ADD CONSTRAINT ck_vendor_close_product_identity
    CHECK (product_id IS NULL OR product_id > 0);
