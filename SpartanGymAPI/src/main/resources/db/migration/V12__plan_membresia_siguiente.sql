ALTER TABLE socios
    ADD COLUMN tipo_membresia_siguiente_id INTEGER,
    ADD CONSTRAINT fk_socios_tipo_membresia_siguiente
        FOREIGN KEY (tipo_membresia_siguiente_id)
        REFERENCES tipos_membresia(id)
        ON DELETE SET NULL;

ALTER TABLE membresias_socio
    DROP CONSTRAINT IF EXISTS membresias_socio_estado_check,
    ADD CONSTRAINT ck_membresias_socio_estado
        CHECK (estado IN ('Activa', 'Vencida', 'Cancelada', 'Renovada', 'Pendiente', 'Programada'));

CREATE UNIQUE INDEX idx_membresia_programada_unica
    ON membresias_socio (socio_id)
    WHERE estado = 'Programada';
