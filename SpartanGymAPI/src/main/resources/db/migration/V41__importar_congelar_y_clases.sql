-- Socios que el gimnasio ya tenía y pasó desde un archivo (#114).
CREATE TABLE socio_importaciones (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    archivo VARCHAR(150),
    importados INTEGER NOT NULL,
    creada_por VARCHAR(100),
    creada_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    invitados_en TIMESTAMPTZ,
    deshecha_en TIMESTAMPTZ
);
CREATE INDEX idx_socio_importaciones_gimnasio ON socio_importaciones (gimnasio_id, creada_en DESC);
ALTER TABLE socios
    ADD COLUMN importacion_id UUID REFERENCES socio_importaciones(id) ON DELETE SET NULL,
    -- La congelación de ahora (o la última). Mientras hoy esté entre las dos, el socio no entra.
    ADD COLUMN congelado_desde DATE,
    ADD COLUMN congelado_hasta DATE,
    ADD CONSTRAINT ck_socios_congelado CHECK ((congelado_desde IS NULL) = (congelado_hasta IS NULL) AND congelado_hasta >= congelado_desde);
CREATE INDEX idx_socios_importacion ON socios (importacion_id) WHERE importacion_id IS NOT NULL;

-- Una membresía importada se pagó antes de usar el sistema: no tiene cobro.
ALTER TABLE membresias_socio ALTER COLUMN pago_id DROP NOT NULL;

-- Cuántos días se le corrió la fecha a cada membresía, y por qué.
CREATE TABLE congelaciones (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    socio_id UUID NOT NULL REFERENCES socios(usuario_id) ON DELETE CASCADE,
    membresia_id UUID NOT NULL REFERENCES membresias_socio(id) ON DELETE CASCADE,
    desde DATE NOT NULL,
    hasta DATE NOT NULL,
    dias INTEGER NOT NULL CONSTRAINT ck_congelaciones_dias CHECK (dias >= 0),
    motivo VARCHAR(200),
    creada_por VARCHAR(100),
    creada_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reanudada_por VARCHAR(100),
    reanudada_en TIMESTAMPTZ
);
CREATE INDEX idx_congelaciones_socio ON congelaciones (socio_id, creada_en DESC);
CREATE INDEX idx_congelaciones_membresia ON congelaciones (membresia_id);
CREATE INDEX idx_congelaciones_gimnasio ON congelaciones (gimnasio_id);

-- Clases de cada semana, con cupo.
CREATE TABLE clases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    sucursal_id UUID NOT NULL REFERENCES sucursales(id) ON DELETE CASCADE,
    nombre VARCHAR(80) NOT NULL,
    descripcion VARCHAR(300),
    instructor VARCHAR(100),
    dia_semana SMALLINT NOT NULL CONSTRAINT ck_clases_dia CHECK (dia_semana BETWEEN 1 AND 7),
    hora TIME NOT NULL,
    minutos SMALLINT NOT NULL CONSTRAINT ck_clases_minutos CHECK (minutos BETWEEN 10 AND 300),
    cupo SMALLINT NOT NULL CONSTRAINT ck_clases_cupo CHECK (cupo BETWEEN 1 AND 500),
    quitada_en TIMESTAMPTZ
);
CREATE INDEX idx_clases_gimnasio ON clases (gimnasio_id, sucursal_id) WHERE quitada_en IS NULL;

CREATE TABLE clase_reservas (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    clase_id UUID NOT NULL REFERENCES clases(id) ON DELETE CASCADE,
    socio_id UUID NOT NULL REFERENCES socios(usuario_id) ON DELETE CASCADE,
    fecha DATE NOT NULL,
    asistio BOOLEAN,
    creada_por VARCHAR(100),
    creada_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ux_clase_reservas UNIQUE (clase_id, fecha, socio_id)
);
CREATE INDEX idx_clase_reservas_socio ON clase_reservas (socio_id, fecha);
CREATE INDEX idx_clase_reservas_gimnasio ON clase_reservas (gimnasio_id);

-- Donde el gimnasio cobra con tarjeta: su propio enlace del banco o de la pasarela.
ALTER TABLE cuentas_bancarias ADD COLUMN enlace_pago VARCHAR(300);
