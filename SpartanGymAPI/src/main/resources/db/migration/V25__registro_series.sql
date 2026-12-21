-- Registro de entrenamiento: qué peso y cuántas repeticiones hizo el socio en cada serie.
-- Los ids los genera el celular: así un reintento no duplica. El peso va siempre en kilos.

-- Una ida a entrenar una rutina.
CREATE TABLE sesiones_entrenamiento (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios (id),
    socio_id UUID NOT NULL REFERENCES socios (usuario_id) ON DELETE CASCADE,
    -- El historial sobrevive a la rutina: por eso también se copia su nombre.
    rutina_id UUID REFERENCES rutinas (id) ON DELETE SET NULL,
    rutina_nombre VARCHAR(140),
    iniciada_en TIMESTAMPTZ NOT NULL,
    -- Día del gimnasio. Se calcula una vez, al crear la sesión.
    fecha DATE NOT NULL,
    creada_en TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_sesiones_entrenamiento_socio
    ON sesiones_entrenamiento (gimnasio_id, socio_id, fecha DESC);

-- Una fila por serie. No hay clave única por número: si dos celulares usaran el mismo, una
-- serie real quedaría sin poder subirse.
CREATE TABLE series_entrenamiento (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios (id),
    socio_id UUID NOT NULL REFERENCES socios (usuario_id) ON DELETE CASCADE,
    sesion_id UUID NOT NULL REFERENCES sesiones_entrenamiento (id) ON DELETE CASCADE,
    -- Al ejercicio y no a detalle_rutinas: editar la rutina rehace esas filas.
    ejercicio_id INT NOT NULL REFERENCES ejercicios (id),
    numero SMALLINT NOT NULL CHECK (numero BETWEEN 1 AND 50),
    peso_kg NUMERIC(6, 2) NOT NULL CHECK (peso_kg BETWEEN 0 AND 1000),
    repeticiones SMALLINT NOT NULL CHECK (repeticiones BETWEEN 1 AND 500),
    realizada_en TIMESTAMPTZ NOT NULL,
    revision INT NOT NULL CHECK (revision >= 1),
    -- Borrado lógico: la fila queda para que un reintento atrasado no la reviva.
    eliminada BOOLEAN NOT NULL DEFAULT FALSE,
    registrada_en TIMESTAMPTZ NOT NULL,
    actualizada_en TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_series_entrenamiento_socio_ejercicio
    ON series_entrenamiento (gimnasio_id, socio_id, ejercicio_id, realizada_en DESC);
CREATE INDEX idx_series_entrenamiento_sesion
    ON series_entrenamiento (sesion_id);

-- En las máquinas asistidas más peso significa más ayuda: el récord saldría al revés.
ALTER TABLE ejercicios
    ADD COLUMN peso_es_asistencia BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE ejercicios
SET peso_es_asistencia = TRUE
WHERE codigo IN ('0009', '0015', '0017', '0019', '0572', '1431', '1432', '2364');
