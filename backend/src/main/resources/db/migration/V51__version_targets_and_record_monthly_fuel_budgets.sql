-- SR-17: audited configuration revisions, explicit fuel budgets, and shift-scoped approvals.
-- No budgets or shares are seeded and existing approvals keep their original numeric snapshots.
ALTER TABLE sales_targets ADD COLUMN revision BIGINT NOT NULL DEFAULT 0 CHECK (revision >= 0);
CREATE TABLE sales_target_revision (
 target_id BIGINT NOT NULL REFERENCES sales_targets(id), revision BIGINT NOT NULL CHECK (revision > 0),
 old_value NUMERIC(30,12) NOT NULL, new_value NUMERIC(30,12) NOT NULL,
 old_maximum NUMERIC(30,12), new_maximum NUMERIC(30,12),
 actor VARCHAR(120) NOT NULL, reason VARCHAR(500) NOT NULL CHECK (length(trim(reason)) > 0),
 changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(target_id,revision)
);
CREATE TABLE sales_monthly_fuel_target (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 target_year INTEGER NOT NULL CHECK (target_year BETWEEN 1 AND 9999),
 target_month SMALLINT NOT NULL CHECK (target_month BETWEEN 1 AND 12),
 fuel_type VARCHAR(20) NOT NULL CHECK (fuel_type IN ('MOTOR','DIESEL','EXTRA','MAX_PRO')),
 amount NUMERIC(30,12) NOT NULL CHECK (amount >= 0 AND amount <> 'NaN'::numeric),
 source VARCHAR(500) NOT NULL CHECK (length(trim(source)) > 0),
 revision BIGINT NOT NULL CHECK (revision >= 0), actor VARCHAR(120) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(target_year,target_month,fuel_type,revision)
);
ALTER TABLE statistics_individual_target ADD COLUMN worked_code VARCHAR(100)
 CHECK (worked_code IS NULL OR length(trim(worked_code)) > 0);
CREATE INDEX idx_individual_target_exact_scope ON statistics_individual_target(date_from,date_to,measure,worked_code,worker_id,id DESC);
