ALTER TABLE socios
    ADD COLUMN IF NOT EXISTS entrenador_asignado_id UUID REFERENCES personal(usuario_id);

CREATE INDEX IF NOT EXISTS idx_socios_entrenador
    ON socios (gimnasio_id, entrenador_asignado_id);

CREATE TABLE conversaciones (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    socio_id UUID NOT NULL REFERENCES socios(usuario_id) ON DELETE CASCADE,
    entrenador_id UUID NOT NULL REFERENCES personal(usuario_id),
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    creada_en TIMESTAMPTZ NOT NULL,
    ultimo_mensaje_en TIMESTAMPTZ
);

CREATE UNIQUE INDEX ux_conversacion_activa_socio
    ON conversaciones(gimnasio_id, socio_id)
    WHERE activa = TRUE;

CREATE INDEX idx_conversaciones_entrenador
    ON conversaciones(gimnasio_id, entrenador_id, activa, ultimo_mensaje_en DESC);

CREATE TABLE mensajes_conversacion (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    conversacion_id UUID NOT NULL REFERENCES conversaciones(id) ON DELETE CASCADE,
    autor_id UUID NOT NULL REFERENCES usuarios(id),
    autor_rol VARCHAR(30) NOT NULL,
    texto VARCHAR(1000) NOT NULL,
    enviado_en TIMESTAMPTZ NOT NULL,
    leido_en TIMESTAMPTZ
);

CREATE INDEX idx_mensajes_conversacion_fecha
    ON mensajes_conversacion(conversacion_id, enviado_en ASC);
