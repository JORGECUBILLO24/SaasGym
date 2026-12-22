ALTER TABLE gimnasios
    ADD COLUMN IF NOT EXISTS moneda VARCHAR(3) NOT NULL DEFAULT 'NIO';

ALTER TABLE gimnasios
    DROP CONSTRAINT IF EXISTS ck_gimnasios_moneda;

ALTER TABLE gimnasios
    ADD CONSTRAINT ck_gimnasios_moneda CHECK (moneda IN ('NIO', 'USD'));
