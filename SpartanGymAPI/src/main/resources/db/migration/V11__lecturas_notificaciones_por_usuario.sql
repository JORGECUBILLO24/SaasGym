CREATE TABLE notificacion_lecturas (
    notificacion_id UUID NOT NULL REFERENCES notificaciones(id) ON DELETE CASCADE,
    usuario_id UUID NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    CONSTRAINT pk_notificacion_lecturas PRIMARY KEY (notificacion_id, usuario_id)
);

CREATE INDEX idx_notificacion_lecturas_gimnasio_usuario
    ON notificacion_lecturas (gimnasio_id, usuario_id, notificacion_id);
