-- Correos que no salieron a la primera. Los que llevan códigos, enlaces o contraseñas no se guardan aquí.
CREATE TABLE correos_pendientes (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    -- El correo entero en JSON. Se vacía al darlo por fallido: ya no se va a enviar.
    contenido TEXT,
    asunto VARCHAR(300) NOT NULL,
    estado VARCHAR(10) NOT NULL DEFAULT 'Pendiente'
        CONSTRAINT ck_correos_pendientes_estado CHECK (estado IN ('Pendiente', 'Fallido')),
    reintentos SMALLINT NOT NULL DEFAULT 0,
    proximo_intento TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ultimo_error VARCHAR(300),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_correos_pendientes_contenido CHECK (estado = 'Fallido' OR contenido IS NOT NULL)
);
CREATE INDEX idx_correos_pendientes_proximo ON correos_pendientes (proximo_intento) WHERE estado = 'Pendiente';

-- Errores del servidor, juntando los iguales. Solo la plantilla del mensaje: nunca datos de clientes.
CREATE TABLE incidentes (
    huella CHAR(64) PRIMARY KEY,
    origen VARCHAR(200) NOT NULL,
    mensaje VARCHAR(300) NOT NULL,
    excepcion VARCHAR(200),
    veces INTEGER NOT NULL,
    primera_vez TIMESTAMPTZ NOT NULL,
    ultima_vez TIMESTAMPTZ NOT NULL,
    avisado_en TIMESTAMPTZ
);

-- Lo anota el respaldo automático al terminar de subir la copia.
CREATE TABLE respaldos (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    terminado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    tamano_bytes BIGINT NOT NULL CONSTRAINT ck_respaldos_tamano CHECK (tamano_bytes > 0)
);

-- Segundo paso al entrar en la plataforma. El secreto va cifrado con una clave que no está en la base.
CREATE TABLE segundo_factor (
    usuario_id UUID PRIMARY KEY REFERENCES usuarios(id) ON DELETE CASCADE,
    secreto VARCHAR(200) NOT NULL,
    activado_en TIMESTAMPTZ,
    -- El último paso de 30 s aceptado: un código visto por otro no vuelve a servir.
    ultimo_paso BIGINT NOT NULL DEFAULT 0
);
CREATE TABLE segundo_factor_respaldos (
    usuario_id UUID NOT NULL REFERENCES segundo_factor(usuario_id) ON DELETE CASCADE,
    huella CHAR(64) NOT NULL,
    PRIMARY KEY (usuario_id, huella)
);

-- Qué avisos de suscripción ya se le mandaron al dueño, para cada vencimiento.
CREATE TABLE suscripcion_avisos (
    gimnasio_id UUID NOT NULL REFERENCES suscripciones(gimnasio_id) ON DELETE CASCADE,
    vence_el DATE NOT NULL,
    momento VARCHAR(10) NOT NULL
        CONSTRAINT ck_suscripcion_avisos_momento CHECK (momento IN ('SIETE_DIAS', 'TRES_DIAS', 'VENCIDA', 'SUSPENDIDA')),
    enviado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (gimnasio_id, vence_el, momento)
);
