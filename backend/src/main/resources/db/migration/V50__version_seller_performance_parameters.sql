-- Explicit approved inputs only. No targets, classifications or commercial factors are seeded.
CREATE TABLE statistics_individual_target (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 worker_id UUID NOT NULL CHECK(worker_id <> '00000000-0000-0000-0000-000000000000'),
 date_from DATE NOT NULL, date_to DATE NOT NULL CHECK(date_to >= date_from),
 measure VARCHAR(20) NOT NULL CHECK(measure IN ('FUEL_GALLONS','BASKET_COP')),
 unit VARCHAR(10) NOT NULL,
 amount NUMERIC(30,12) NOT NULL CHECK(amount >= 0),
 source VARCHAR(500) NOT NULL CHECK(length(trim(source)) > 0),
 created_by VARCHAR(120) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CHECK((measure='FUEL_GALLONS' AND unit='GALLONS') OR (measure='BASKET_COP' AND unit='COP'))
);
CREATE INDEX idx_individual_target_period ON statistics_individual_target(date_from,date_to,measure,worker_id,id DESC);
CREATE TABLE statistics_shift_multiplier (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 date_from DATE NOT NULL, date_to DATE NOT NULL CHECK(date_to >= date_from),
 measure VARCHAR(20) NOT NULL CHECK(measure IN ('FUEL_GALLONS','BASKET_COP')),
 period VARCHAR(5) NOT NULL CHECK(period IN ('DAY','NIGHT')),
 unit VARCHAR(20) NOT NULL CHECK(unit='DIMENSIONLESS'),
 multiplier NUMERIC(30,12) NOT NULL CHECK(multiplier > 0),
 source VARCHAR(500) NOT NULL CHECK(length(trim(source)) > 0),
 created_by VARCHAR(120) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_shift_multiplier_period ON statistics_shift_multiplier(date_from,date_to,measure,period,id DESC);
CREATE TABLE statistics_shift_classification (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 worked_code VARCHAR(100) NOT NULL CHECK(length(trim(worked_code)) > 0),
 date_from DATE NOT NULL, date_to DATE NOT NULL CHECK(date_to >= date_from),
 period VARCHAR(5) NOT NULL CHECK(period IN ('DAY','NIGHT')),
 source VARCHAR(500) NOT NULL CHECK(length(trim(source)) > 0),
 created_by VARCHAR(120) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_shift_classification_period ON statistics_shift_classification(worked_code,date_from,date_to,id DESC);
