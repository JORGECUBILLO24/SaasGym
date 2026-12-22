-- Lo que cada gimnasio le paga a la plataforma. Aparte de gimnasios.moneda, que es la moneda con la
-- que el gimnasio le cobra a sus socios.
--
-- Un gimnasio sin fila aquí no tiene cobro y no puede suspenderse por pago. Por eso esta migración no
-- crea ninguna: los que ya existen siguen exactamente igual.
CREATE TABLE suscripciones (
    gimnasio_id UUID PRIMARY KEY REFERENCES gimnasios(id),
    modalidad VARCHAR(10) NOT NULL DEFAULT 'SIN_COBRO'
        CONSTRAINT ck_suscripciones_modalidad CHECK (modalidad IN ('SIN_COBRO', 'PRUEBA', 'COBRO')),
    -- Último día pagado o de prueba. El estado no se guarda: sale de esta fecha y de la de hoy.
    vence_el DATE,
    -- Desde cuándo vale esa fecha: poner una pasada no cuenta como llevar días suspendido.
    vigencia_cambiada_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    precio_base NUMERIC(12, 2) NOT NULL DEFAULT 0
        CONSTRAINT ck_suscripciones_precio CHECK (precio_base >= 0),
    moneda_cobro VARCHAR(3) NOT NULL DEFAULT 'NIO'
        CONSTRAINT ck_suscripciones_moneda CHECK (moneda_cobro IN ('NIO', 'USD')),
    CONSTRAINT ck_suscripciones_fecha CHECK ((modalidad = 'SIN_COBRO') = (vence_el IS NULL)),
    -- La plataforma no es un gimnasio: no se cobra ni se suspende a sí misma.
    CONSTRAINT ck_suscripciones_no_plataforma CHECK (gimnasio_id <> '00000000-0000-4000-8000-000000000001')
);

-- Solo suman al total: no activan ni apagan funciones.
CREATE TABLE suscripcion_extras (
    gimnasio_id UUID NOT NULL REFERENCES suscripciones(gimnasio_id),
    posicion SMALLINT NOT NULL,
    nombre VARCHAR(80) NOT NULL,
    monto NUMERIC(12, 2) NOT NULL CONSTRAINT ck_suscripcion_extras_monto CHECK (monto >= 0),
    PRIMARY KEY (gimnasio_id, posicion)
);

-- Pagos anotados a mano por la plataforma. No se borran ni se corrigen: se anulan.
-- Los correos van como texto para que el registro sobreviva a las cuentas.
CREATE TABLE suscripcion_pagos (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    gimnasio_id UUID NOT NULL REFERENCES suscripciones(gimnasio_id),
    -- La genera la web al abrir el formulario: el segundo clic trae la misma y no crea otro pago.
    clave UUID NOT NULL,
    fecha DATE NOT NULL,
    monto NUMERIC(12, 2) NOT NULL CONSTRAINT ck_suscripcion_pagos_monto CHECK (monto > 0),
    moneda VARCHAR(3) NOT NULL CONSTRAINT ck_suscripcion_pagos_moneda CHECK (moneda IN ('NIO', 'USD')),
    metodo VARCHAR(20) NOT NULL,
    meses SMALLINT NOT NULL CONSTRAINT ck_suscripcion_pagos_meses CHECK (meses BETWEEN 1 AND 24),
    nota VARCHAR(300),
    registrado_por UUID REFERENCES usuarios(id) ON DELETE SET NULL,
    registrado_por_correo VARCHAR(100) NOT NULL,
    registrado_en TIMESTAMPTZ NOT NULL,
    anulado_por UUID REFERENCES usuarios(id) ON DELETE SET NULL,
    anulado_por_correo VARCHAR(100),
    anulado_en TIMESTAMPTZ,
    anulado_motivo VARCHAR(300),
    CONSTRAINT uq_suscripcion_pagos_clave UNIQUE (gimnasio_id, clave),
    CONSTRAINT uq_suscripcion_pagos_gimnasio UNIQUE (id, gimnasio_id),
    CONSTRAINT ck_suscripcion_pagos_anulado CHECK (
        (anulado_en IS NULL AND anulado_por_correo IS NULL AND anulado_motivo IS NULL)
        OR (anulado_en IS NOT NULL AND anulado_por_correo IS NOT NULL AND anulado_motivo IS NOT NULL))
);

-- Todo lo que movió el vencimiento, en orden. Repasarlo sin un pago anulado da la fecha correcta
-- aunque después haya otros pagos o días de regalo (ver ReglaSuscripcion.calcular).
CREATE TABLE suscripcion_movimientos (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES suscripciones(gimnasio_id),
    tipo VARCHAR(10) NOT NULL,
    modalidad VARCHAR(10),
    vence_el DATE,
    dias SMALLINT,
    pago_id UUID UNIQUE,
    -- El día desde el que cuenta, si el gimnasio estaba suspendido por pago o sin cobro.
    desde DATE,
    -- Solo en los días de regalo: el doble clic tampoco los suma dos veces.
    clave UUID,
    CONSTRAINT fk_suscripcion_movimientos_pago FOREIGN KEY (pago_id, gimnasio_id)
        REFERENCES suscripcion_pagos (id, gimnasio_id),
    CONSTRAINT uq_suscripcion_movimientos_clave UNIQUE (gimnasio_id, clave),
    -- IS TRUE: con un NULL la condición no sería ni falsa ni verdadera, y un CHECK así deja pasar.
    CONSTRAINT ck_suscripcion_movimientos_tipo CHECK ((
        (tipo = 'VIGENCIA' AND modalidad IN ('SIN_COBRO', 'PRUEBA', 'COBRO')
            AND (modalidad = 'SIN_COBRO') = (vence_el IS NULL) AND dias IS NULL AND pago_id IS NULL)
        OR (tipo = 'DIAS' AND dias > 0 AND clave IS NOT NULL AND modalidad IS NULL AND pago_id IS NULL)
        OR (tipo = 'PAGO' AND pago_id IS NOT NULL AND modalidad IS NULL AND dias IS NULL)
    ) IS TRUE)
);

CREATE INDEX idx_suscripcion_movimientos_gimnasio ON suscripcion_movimientos (gimnasio_id, id);

-- Quién hizo qué y cuándo con cada gimnasio, desde la plataforma. Los enlaces de acceso no van aquí:
-- ya tienen su registro en enlaces_acceso_generados. Nunca guarda nada de los socios.
CREATE TABLE plataforma_eventos (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    tipo VARCHAR(40) NOT NULL,
    -- Sin autor: lo que pasa solo, al cumplirse la fecha.
    autor_id UUID REFERENCES usuarios(id) ON DELETE SET NULL,
    autor_correo VARCHAR(100),
    ocurrido_en TIMESTAMPTZ NOT NULL,
    detalle VARCHAR(600)
);

CREATE INDEX idx_plataforma_eventos_gimnasio ON plataforma_eventos (gimnasio_id, ocurrido_en DESC, id DESC);
