-- Días en que el gimnasio cierra (feriados, mantenimiento...). Los marca el admin desde la web
-- con el selector de fecha. Un día cerrado no cuenta como falta para la racha.
CREATE TABLE dias_cierre (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    fecha DATE NOT NULL,
    motivo VARCHAR(80),
    creado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_dias_cierre_gimnasio_fecha UNIQUE (gimnasio_id, fecha)
);
