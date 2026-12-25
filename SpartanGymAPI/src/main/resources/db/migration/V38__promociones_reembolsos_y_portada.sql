-- Lo que falta para vender por internet: planes en la página principal, promociones, reembolsos,
-- el contacto de ventas y un número corto para encontrar a cada cliente.

-- Número de cliente: más fácil de dictar que el id. Empieza en 1001 y sigue el orden de alta.
CREATE SEQUENCE gimnasios_numero_seq START WITH 1001;
ALTER TABLE gimnasios ADD COLUMN numero INTEGER;
UPDATE gimnasios g SET numero = orden.numero
  FROM (SELECT id, 1000 + ROW_NUMBER() OVER (ORDER BY fecha_alta, id) AS numero
          FROM gimnasios WHERE NOT es_plataforma) orden
 WHERE orden.id = g.id;
SELECT setval('gimnasios_numero_seq', COALESCE(MAX(numero), 1000) + 1, FALSE) FROM gimnasios;
ALTER TABLE gimnasios ALTER COLUMN numero SET DEFAULT nextval('gimnasios_numero_seq');
ALTER SEQUENCE gimnasios_numero_seq OWNED BY gimnasios.numero;
CREATE UNIQUE INDEX ux_gimnasios_numero ON gimnasios (numero);

-- false: plan especial, solo se asigna a mano. Los que ya existen no se publican solos.
ALTER TABLE planes_plataforma ADD COLUMN publico BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE promociones_plataforma (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    nombre VARCHAR(60) NOT NULL,
    tipo VARCHAR(10) NOT NULL CONSTRAINT ck_promociones_tipo CHECK (tipo IN ('PORCENTAJE', 'MONTO')),
    valor NUMERIC(12, 2) NOT NULL,
    -- Solo si descuenta un monto: no se convierte de una moneda a otra.
    moneda VARCHAR(3),
    -- Cuántos meses rebaja a quien la recibe; NULL = mientras sea cliente.
    meses SMALLINT CONSTRAINT ck_promociones_meses CHECK (meses BETWEEN 1 AND 36),
    -- NULL = para cualquier plan.
    plan_id UUID REFERENCES planes_plataforma(id) ON DELETE CASCADE,
    -- Entre qué días se ofrece. NULL = sin límite por ese lado.
    empieza_el DATE,
    termina_el DATE,
    publica BOOLEAN NOT NULL DEFAULT FALSE,
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT ck_promociones_valor CHECK (valor > 0 AND (tipo <> 'PORCENTAJE' OR valor <= 100)),
    CONSTRAINT ck_promociones_moneda CHECK ((
        (tipo = 'PORCENTAJE' AND moneda IS NULL) OR (tipo = 'MONTO' AND moneda IN ('NIO', 'USD'))) IS TRUE),
    CONSTRAINT ck_promociones_fechas CHECK (termina_el IS NULL OR empieza_el IS NULL OR termina_el >= empieza_el)
);

CREATE UNIQUE INDEX ux_promociones_plataforma_nombre ON promociones_plataforma (LOWER(nombre));
CREATE INDEX idx_promociones_plan ON promociones_plataforma (plan_id);

-- El descuento de un cliente es una copia: cambiar la promoción no le cambia el trato a quien ya la tiene.
ALTER TABLE suscripciones
    ADD COLUMN promocion_id UUID REFERENCES promociones_plataforma(id) ON DELETE SET NULL,
    ADD COLUMN descuento_nombre VARCHAR(60),
    ADD COLUMN descuento_tipo VARCHAR(10) CONSTRAINT ck_suscripciones_descuento_tipo CHECK (descuento_tipo IN ('PORCENTAJE', 'MONTO')),
    ADD COLUMN descuento_valor NUMERIC(12, 2),
    -- Último día con descuento; NULL = no termina.
    ADD COLUMN descuento_hasta DATE,
    ADD CONSTRAINT ck_suscripciones_descuento CHECK ((
        (descuento_tipo IS NULL AND descuento_nombre IS NULL AND descuento_valor IS NULL AND descuento_hasta IS NULL AND promocion_id IS NULL)
        OR (descuento_tipo IS NOT NULL AND descuento_nombre IS NOT NULL AND descuento_valor > 0
            AND (descuento_tipo <> 'PORCENTAJE' OR descuento_valor <= 100))) IS TRUE);

CREATE INDEX idx_suscripciones_promocion ON suscripciones (promocion_id);

-- Dinero devuelto de un pago que sí se hizo. Un pago anotado por error se anula; no se reembolsa.
-- Igual que los pagos: no se borran, se anulan.
CREATE TABLE suscripcion_reembolsos (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    gimnasio_id UUID NOT NULL REFERENCES suscripciones(gimnasio_id),
    pago_id UUID NOT NULL,
    clave UUID NOT NULL,
    fecha DATE NOT NULL,
    monto NUMERIC(12, 2) NOT NULL CONSTRAINT ck_suscripcion_reembolsos_monto CHECK (monto > 0),
    metodo VARCHAR(20) NOT NULL,
    motivo VARCHAR(300) NOT NULL,
    -- Meses de servicio que se le quitan con la devolución.
    meses SMALLINT NOT NULL DEFAULT 0 CONSTRAINT ck_suscripcion_reembolsos_meses CHECK (meses BETWEEN 0 AND 24),
    registrado_por UUID REFERENCES usuarios(id) ON DELETE SET NULL,
    registrado_por_correo VARCHAR(100) NOT NULL,
    registrado_en TIMESTAMPTZ NOT NULL,
    anulado_por UUID REFERENCES usuarios(id) ON DELETE SET NULL,
    anulado_por_correo VARCHAR(100),
    anulado_en TIMESTAMPTZ,
    anulado_motivo VARCHAR(300),
    CONSTRAINT uq_suscripcion_reembolsos_clave UNIQUE (gimnasio_id, clave),
    CONSTRAINT fk_suscripcion_reembolsos_pago FOREIGN KEY (pago_id, gimnasio_id)
        REFERENCES suscripcion_pagos (id, gimnasio_id),
    CONSTRAINT ck_suscripcion_reembolsos_anulado CHECK (
        (anulado_en IS NULL AND anulado_por_correo IS NULL AND anulado_motivo IS NULL)
        OR (anulado_en IS NOT NULL AND anulado_por_correo IS NOT NULL AND anulado_motivo IS NOT NULL))
);

CREATE INDEX idx_suscripcion_reembolsos_pago ON suscripcion_reembolsos (pago_id, gimnasio_id);

-- Lo que la plataforma escribe para la página principal. Una sola fila, vacía hasta que lo llenen.
CREATE TABLE producto_ajustes (
    id SMALLINT PRIMARY KEY DEFAULT 1 CONSTRAINT ck_producto_ajustes_unica CHECK (id = 1),
    correo VARCHAR(100),
    whatsapp VARCHAR(15),
    politica_reembolso TEXT,
    politica_publicada BOOLEAN NOT NULL DEFAULT FALSE,
    politica_cambiada_el DATE,
    actualizado_por_correo VARCHAR(100),
    actualizado_en TIMESTAMPTZ,
    CONSTRAINT ck_producto_ajustes_politica CHECK (NOT politica_publicada OR politica_reembolso IS NOT NULL)
);

INSERT INTO producto_ajustes (id) VALUES (1);
