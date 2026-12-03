ALTER TABLE sales_distribution_profiles
    ADD COLUMN effective_from_month DATE,
    ADD CONSTRAINT ck_distribution_profile_month CHECK
        (effective_from_month IS NULL OR EXTRACT(DAY FROM effective_from_month) = 1);

CREATE UNIQUE INDEX uq_distribution_profile_month
    ON sales_distribution_profiles (effective_from_month)
    WHERE effective_from_month IS NOT NULL;
