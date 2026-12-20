-- Cada entrada guarda la decisión de acceso que se tomó en ese momento (Permitido, Sin membresia,
-- Suspendido o Denegado). La racha solo cuenta las entradas permitidas: antes una entrada
-- rechazada en recepción también sumaba un día. Las entradas anteriores quedan sin estado
-- (NULL) porque no se sabe qué decisión tuvieron; se siguen contando para no cortar rachas.
ALTER TABLE asistencias
    ADD COLUMN IF NOT EXISTS estado_acceso VARCHAR(20);

ALTER TABLE asistencias
    ADD CONSTRAINT ck_asistencias_estado_acceso
    CHECK (estado_acceso IS NULL OR estado_acceso IN ('Permitido', 'Sin membresia', 'Suspendido', 'Denegado'));
