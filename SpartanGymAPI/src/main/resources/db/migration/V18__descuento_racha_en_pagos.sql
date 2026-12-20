-- Descuento por racha aplicado al cobrar una renovación (en mostrador o por transferencia). El
-- monto ya es lo cobrado (con descuento); estas columnas guardan cuánto se descontó y por qué.
ALTER TABLE pagos
    ADD COLUMN IF NOT EXISTS descuento_porcentaje INTEGER,
    ADD COLUMN IF NOT EXISTS descuento_monto NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS descuento_motivo VARCHAR(120);

ALTER TABLE pagos
    ADD CONSTRAINT ck_pagos_descuento_porcentaje
    CHECK (descuento_porcentaje IS NULL OR descuento_porcentaje BETWEEN 1 AND 100);

-- La transferencia que reporta el socio queda con el precio con descuento que vio en la app.
ALTER TABLE solicitudes_pago_membresia
    ADD COLUMN IF NOT EXISTS descuento_porcentaje INTEGER,
    ADD COLUMN IF NOT EXISTS descuento_monto NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS descuento_motivo VARCHAR(120);

ALTER TABLE solicitudes_pago_membresia
    ADD CONSTRAINT ck_solicitudes_pago_descuento_porcentaje
    CHECK (descuento_porcentaje IS NULL OR descuento_porcentaje BETWEEN 1 AND 100);
