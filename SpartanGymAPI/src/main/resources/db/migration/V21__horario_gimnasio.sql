-- Horario del gimnasio, uno solo por gimnasio: los días de la semana que abre, la hora de apertura
-- y de cierre, y los meses en que rige ('2026-12,2027-01'). El admin lo arma en la web y el socio
-- lo ve en la app.
CREATE TABLE horario_general (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    dias_semana VARCHAR(20) NOT NULL,
    hora_apertura TIME NOT NULL,
    hora_cierre TIME NOT NULL,
    meses VARCHAR(800) NOT NULL,
    actualizado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_horario_general_gimnasio UNIQUE (gimnasio_id),
    CONSTRAINT ck_horario_general_dias CHECK (dias_semana ~ '^(LU|MA|MI|JU|VI|SA|DO)(,(LU|MA|MI|JU|VI|SA|DO))*$'),
    CONSTRAINT ck_horario_general_meses CHECK (meses ~ '^\d{4}-(0[1-9]|1[0-2])(,\d{4}-(0[1-9]|1[0-2]))*$'),
    CONSTRAINT ck_horario_general_horas CHECK (hora_cierre > hora_apertura)
);

-- Un día que se sale del horario general: cerrado (feriado, mantenimiento) o con otro horario,
-- con una nota opcional que ve el socio. Un día cerrado no cuenta como falta para la racha.
CREATE TABLE dias_especiales (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    fecha DATE NOT NULL,
    cerrado BOOLEAN NOT NULL DEFAULT FALSE,
    hora_apertura TIME,
    hora_cierre TIME,
    nota VARCHAR(200),
    creado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_dias_especiales_gimnasio_fecha UNIQUE (gimnasio_id, fecha),
    -- Abierto con horario especial: las dos horas y en orden. Cerrado: sin horas.
    CONSTRAINT ck_dias_especiales_horas CHECK (
        (cerrado AND hora_apertura IS NULL AND hora_cierre IS NULL)
        OR (NOT cerrado AND hora_apertura IS NULL AND hora_cierre IS NULL AND nota IS NOT NULL)
        OR (NOT cerrado AND hora_apertura IS NOT NULL AND hora_cierre IS NOT NULL AND hora_cierre > hora_apertura)
    )
);

CREATE INDEX idx_dias_especiales_gimnasio_fecha ON dias_especiales (gimnasio_id, fecha);

-- Los días cerrados que ya marcó el admin (V19) pasan a ser días especiales cerrados.
INSERT INTO dias_especiales (id, gimnasio_id, fecha, cerrado, nota, creado_en)
SELECT id, gimnasio_id, fecha, TRUE, motivo, creado_en FROM dias_cierre;

DROP TABLE dias_cierre;
