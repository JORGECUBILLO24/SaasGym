-- Para cadenas: puestos con permisos, historial de cambios, claves para puertas y otros sistemas, y factura fiscal.

-- Un puesto parte de un rol y dice qué de ese rol se puede hacer. Sin puesto, se puede todo lo del rol.
CREATE TABLE puestos (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    nombre VARCHAR(60) NOT NULL,
    rol VARCHAR(30) NOT NULL CONSTRAINT ck_puestos_rol CHECK (rol IN ('ROLE_ADMIN', 'ROLE_RECEPCIONISTA', 'ROLE_ENTRENADOR')),
    permisos VARCHAR(400) NOT NULL DEFAULT '',
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX ux_puestos_nombre ON puestos (gimnasio_id, LOWER(nombre));
-- Sin ON DELETE: borrar un puesto en uso le daría a la persona todo lo de su rol.
ALTER TABLE personal ADD COLUMN puesto_id UUID REFERENCES puestos(id);
CREATE INDEX idx_personal_puesto ON personal (puesto_id) WHERE puesto_id IS NOT NULL;

-- Lo que hizo el personal. No se edita ni se borra desde la aplicación.
CREATE TABLE historial_cambios (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    quien VARCHAR(150) NOT NULL,
    rol VARCHAR(30),
    accion VARCHAR(120) NOT NULL,
    sobre VARCHAR(200),
    -- [{"campo": "Precio", "antes": "900.00", "despues": "950.00"}]
    cambios TEXT
);
CREATE INDEX idx_historial_gimnasio ON historial_cambios (gimnasio_id, id DESC);

-- Con qué entran una puerta o un sistema externo. De la clave solo se guarda la huella.
CREATE TABLE claves_acceso (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    tipo VARCHAR(10) NOT NULL CONSTRAINT ck_claves_tipo CHECK (tipo IN ('PUERTA', 'SISTEMA')),
    nombre VARCHAR(80) NOT NULL,
    sucursal_id UUID REFERENCES sucursales(id) ON DELETE CASCADE,
    todas_las_sucursales BOOLEAN NOT NULL DEFAULT FALSE,
    huella CHAR(64) NOT NULL UNIQUE,
    termina_en VARCHAR(4) NOT NULL,
    creada_por VARCHAR(150),
    creada_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    usada_en TIMESTAMPTZ,
    quitada_en TIMESTAMPTZ,
    CONSTRAINT ck_claves_puerta CHECK (tipo <> 'PUERTA' OR sucursal_id IS NOT NULL)
);
CREATE INDEX idx_claves_gimnasio ON claves_acceso (gimnasio_id) WHERE quitada_en IS NULL;
CREATE INDEX idx_claves_sucursal ON claves_acceso (sucursal_id) WHERE sucursal_id IS NOT NULL;

-- Quién factura. Nace apagado: se enciende cuando el gimnasio dice que su contador revisó los datos.
CREATE TABLE datos_fiscales (
    gimnasio_id UUID PRIMARY KEY REFERENCES gimnasios(id) ON DELETE CASCADE,
    razon_social VARCHAR(150) NOT NULL,
    identificacion VARCHAR(40) NOT NULL,
    direccion VARCHAR(250) NOT NULL,
    telefono VARCHAR(40),
    nombre_impuesto VARCHAR(20) NOT NULL DEFAULT 'IVA',
    leyenda VARCHAR(500),
    contador VARCHAR(120),
    revisado_en TIMESTAMPTZ,
    revisado_por VARCHAR(150)
);

-- El rango de números autorizado de cada sucursal.
CREATE TABLE series_fiscales (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    sucursal_id UUID NOT NULL REFERENCES sucursales(id) ON DELETE CASCADE,
    serie VARCHAR(10) NOT NULL DEFAULT '',
    autorizacion VARCHAR(80) NOT NULL,
    desde BIGINT NOT NULL,
    hasta BIGINT NOT NULL,
    siguiente BIGINT NOT NULL,
    vence DATE,
    CONSTRAINT ux_series_sucursal UNIQUE (sucursal_id),
    CONSTRAINT ck_series_rango CHECK (desde >= 1 AND hasta >= desde AND siguiente BETWEEN desde AND hasta + 1)
);
CREATE INDEX idx_series_gimnasio ON series_fiscales (gimnasio_id);

-- La factura guarda todo como salió: cambiar después los datos del gimnasio no la cambia.
CREATE TABLE facturas_fiscales (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id) ON DELETE CASCADE,
    sucursal_id UUID NOT NULL REFERENCES sucursales(id),
    serie VARCHAR(10) NOT NULL,
    numero BIGINT NOT NULL,
    autorizacion VARCHAR(80) NOT NULL,
    pago_id UUID REFERENCES pagos(id),
    venta_id UUID REFERENCES ventas_productos(id),
    referencia VARCHAR(80),
    emisor TEXT NOT NULL,
    cliente VARCHAR(150) NOT NULL,
    cliente_identificacion VARCHAR(40),
    lineas TEXT NOT NULL,
    subtotal NUMERIC(12, 2) NOT NULL,
    impuesto NUMERIC(12, 2) NOT NULL,
    total NUMERIC(12, 2) NOT NULL,
    moneda VARCHAR(3) NOT NULL,
    metodo_pago VARCHAR(30),
    emitida_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    emitida_por VARCHAR(150),
    anulada_en TIMESTAMPTZ,
    anulada_por VARCHAR(150),
    anulada_motivo VARCHAR(255),
    CONSTRAINT ux_facturas_numero UNIQUE (gimnasio_id, serie, autorizacion, numero),
    CONSTRAINT ck_facturas_origen CHECK ((pago_id IS NULL) <> (venta_id IS NULL))
);
-- Un cobro tiene una sola factura vigente; la anulada conserva su número.
CREATE UNIQUE INDEX ux_facturas_pago ON facturas_fiscales (pago_id) WHERE anulada_en IS NULL;
CREATE UNIQUE INDEX ux_facturas_venta ON facturas_fiscales (venta_id) WHERE anulada_en IS NULL;
CREATE INDEX idx_facturas_gimnasio ON facturas_fiscales (gimnasio_id, emitida_en DESC);
CREATE INDEX idx_facturas_sucursal ON facturas_fiscales (sucursal_id);
