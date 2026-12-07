-- Audit of historical data imports performed from the C-18 migration screen.
-- The repeatable seed stays static: imports only insert new rows and never update or delete seed rows.
CREATE TABLE historical_migration_batch (
    id            BIGSERIAL PRIMARY KEY,
    file_name     VARCHAR(255) NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    total_rows    INTEGER      NOT NULL DEFAULT 0,
    imported_rows INTEGER      NOT NULL DEFAULT 0,
    skipped_rows  INTEGER      NOT NULL DEFAULT 0,
    rejected_rows INTEGER      NOT NULL DEFAULT 0,
    imported_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_historical_batch_status CHECK (status IN ('IMPORTED', 'REJECTED')),
    CONSTRAINT ck_historical_batch_counts CHECK (
        total_rows >= 0 AND imported_rows >= 0 AND skipped_rows >= 0 AND rejected_rows >= 0)
);

CREATE TABLE historical_migration_error (
    id          BIGSERIAL    PRIMARY KEY,
    batch_id    BIGINT       NOT NULL CONSTRAINT fk_historical_error_batch
        REFERENCES historical_migration_batch (id) ON DELETE CASCADE,
    line_number INTEGER      NOT NULL,
    field       VARCHAR(60),
    message     VARCHAR(500) NOT NULL
);

CREATE INDEX ix_historical_migration_error_batch ON historical_migration_error (batch_id);
