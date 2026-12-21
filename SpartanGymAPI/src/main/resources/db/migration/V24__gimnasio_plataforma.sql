-- La plataforma es una fila reservada de gimnasios: ahí viven solo las cuentas que administran
-- gimnasios, separadas de los datos de cualquiera de ellos.
ALTER TABLE gimnasios ADD COLUMN es_plataforma BOOLEAN NOT NULL DEFAULT FALSE;

-- A lo sumo una.
CREATE UNIQUE INDEX ux_gimnasios_plataforma ON gimnasios (es_plataforma) WHERE es_plataforma;

-- Id fijo: es Gimnasio.PLATAFORMA_ID. El slug empieza con guion bajo, que el registro no acepta:
-- ningún gimnasio puede tenerlo.
INSERT INTO gimnasios (id, nombre_comercial, correo, slug, es_plataforma)
VALUES ('00000000-0000-4000-8000-000000000001', 'Plataforma SaasGym', 'plataforma@saasgym.invalid',
        '_plataforma', TRUE);

-- Enlaces que emite la plataforma para dar o devolver el acceso. "Olvidé mi contraseña" es público
-- y no puede anularlos.
ALTER TABLE password_reset_tokens ADD COLUMN de_acceso BOOLEAN NOT NULL DEFAULT FALSE;

-- Quién generó cada enlace, para quién y cuándo. Nunca el enlace ni su huella.
-- Los correos van como texto para que el registro sobreviva a las cuentas.
CREATE TABLE enlaces_acceso_generados (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    administrador_id UUID REFERENCES usuarios(id) ON DELETE SET NULL,
    administrador_correo VARCHAR(100) NOT NULL,
    generado_por UUID REFERENCES usuarios(id) ON DELETE SET NULL,
    generado_por_correo VARCHAR(100) NOT NULL,
    generado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    vence_en TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_enlaces_acceso_generados_gimnasio
    ON enlaces_acceso_generados (gimnasio_id, generado_en DESC);
