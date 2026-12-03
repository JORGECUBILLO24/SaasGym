-- HU-08: recepción y administración actualizan los datos de contacto del socio.
ALTER TABLE socios ADD COLUMN IF NOT EXISTS direccion VARCHAR(200);

-- HU-08 CA3: quién cambió los datos de un socio, qué campos y cuándo. Solo se guardan los
-- nombres de los campos, no los valores, para no duplicar datos personales en el historial.
CREATE TABLE IF NOT EXISTS socio_cambios (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    gimnasio_id UUID NOT NULL,
    socio_id UUID NOT NULL REFERENCES socios(usuario_id) ON DELETE CASCADE,
    actor_id UUID REFERENCES usuarios(id) ON DELETE SET NULL,
    actor_email VARCHAR(100) NOT NULL,
    campos VARCHAR(200) NOT NULL,
    fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_socio_cambios_gimnasio FOREIGN KEY (gimnasio_id) REFERENCES gimnasios(id)
);

CREATE INDEX IF NOT EXISTS idx_socio_cambios_gimnasio_id ON socio_cambios (gimnasio_id);
CREATE INDEX IF NOT EXISTS idx_socio_cambios_socio_fecha ON socio_cambios (socio_id, fecha DESC);
