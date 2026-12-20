-- Descuento por racha aplicado al cobrar una renovación en mostrador. El monto del pago ya es
-- lo cobrado (con descuento); estas columnas guardan cuánto se descontó y por qué recompensa.
ALTER TABLE pagos
    ADD COLUMN IF NOT EXISTS descuento_porcentaje INTEGER,
    ADD COLUMN IF NOT EXISTS descuento_monto NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS descuento_motivo VARCHAR(120);

ALTER TABLE pagos
    ADD CONSTRAINT ck_pagos_descuento_porcentaje
    CHECK (descuento_porcentaje IS NULL OR descuento_porcentaje BETWEEN 1 AND 100);
