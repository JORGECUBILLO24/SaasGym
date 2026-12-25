-- Los planes que vende la plataforma: cuánto cuesta cada uno, cuánto deja crear y qué partes incluye.
-- La V36 es de otra rama (funciones por membresía).
--
-- Un gimnasio sin plan no tiene límites y usa todo. Esta migración no asigna ninguno: los que ya
-- existen siguen exactamente igual.
CREATE TABLE planes_plataforma (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    nombre VARCHAR(60) NOT NULL,
    descripcion VARCHAR(300),
    precio NUMERIC(12, 2) NOT NULL CONSTRAINT ck_planes_precio CHECK (precio >= 0),
    moneda VARCHAR(3) NOT NULL CONSTRAINT ck_planes_moneda CHECK (moneda IN ('NIO', 'USD')),
    -- NULL = sin límite.
    max_sucursales INTEGER CONSTRAINT ck_planes_sucursales CHECK (max_sucursales >= 1),
    max_personal INTEGER CONSTRAINT ck_planes_personal CHECK (max_personal >= 1),
    max_socios INTEGER CONSTRAINT ck_planes_socios CHECK (max_socios >= 1),
    modulos TEXT[] NOT NULL DEFAULT '{}',
    -- false: ya no se ofrece, pero quien lo tiene lo conserva.
    activo BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE UNIQUE INDEX ux_planes_plataforma_nombre ON planes_plataforma (LOWER(nombre));

-- Lo que se le da de más a un gimnasio sin cambiarle el plan.
ALTER TABLE suscripciones
    ADD COLUMN plan_id UUID REFERENCES planes_plataforma(id),
    ADD COLUMN sucursales_adicionales INTEGER NOT NULL DEFAULT 0
        CONSTRAINT ck_suscripciones_sucursales_adicionales CHECK (sucursales_adicionales >= 0),
    ADD COLUMN personal_adicional INTEGER NOT NULL DEFAULT 0
        CONSTRAINT ck_suscripciones_personal_adicional CHECK (personal_adicional >= 0),
    ADD COLUMN socios_adicionales INTEGER NOT NULL DEFAULT 0
        CONSTRAINT ck_suscripciones_socios_adicionales CHECK (socios_adicionales >= 0),
    ADD COLUMN modulos_adicionales TEXT[] NOT NULL DEFAULT '{}';

CREATE INDEX idx_suscripciones_plan ON suscripciones (plan_id);

-- Quien ya entró hoy puede volver a pasar, pero el día se cuenta una vez: el segundo código no crea
-- otra asistencia, solo queda gastado aquí con la hora en que se usó.
CREATE TABLE asistencia_reingresos (
    qr_token_hash VARCHAR(64) PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    asistencia_id UUID NOT NULL REFERENCES asistencias(id) ON DELETE CASCADE,
    ocurrido_en TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_asistencia_reingresos_asistencia ON asistencia_reingresos (asistencia_id);
