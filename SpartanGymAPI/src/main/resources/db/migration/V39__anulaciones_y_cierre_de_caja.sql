-- Control del dinero: quién cobró, anular sin borrar y cerrar la caja por sucursal.

CREATE TABLE cierres_caja (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    sucursal_id UUID NOT NULL REFERENCES sucursales(id),
    -- En la hora del servidor, como fecha_transaccion.
    desde TIMESTAMP NOT NULL,
    hasta TIMESTAMP NOT NULL,
    -- El dinero con que empezó la caja; va incluido en esperado y en contado.
    fondo NUMERIC(12, 2) NOT NULL CONSTRAINT ck_cierres_caja_fondo CHECK (fondo >= 0),
    -- Lo que entró por todos los métodos, menos gastos y devoluciones.
    neto NUMERIC(12, 2) NOT NULL,
    -- Solo efectivo: es lo único que se cuenta.
    esperado NUMERIC(12, 2) NOT NULL,
    contado NUMERIC(12, 2) NOT NULL CONSTRAINT ck_cierres_caja_contado CHECK (contado >= 0),
    nota VARCHAR(255),
    cerrado_por VARCHAR(150) NOT NULL
);
CREATE INDEX idx_cierres_caja_sucursal ON cierres_caja (gimnasio_id, sucursal_id, hasta DESC);

-- cierre_id: el cierre que contó el cobro. cierre_anulacion_id: el que contó su devolución, si se anuló después.
ALTER TABLE pagos
    ADD COLUMN sucursal_id UUID REFERENCES sucursales(id),
    ADD COLUMN cobrado_por VARCHAR(150),
    ADD COLUMN anulado_en TIMESTAMP,
    ADD COLUMN anulado_por VARCHAR(150),
    ADD COLUMN anulado_motivo VARCHAR(255),
    ADD COLUMN cierre_id UUID REFERENCES cierres_caja(id),
    ADD COLUMN cierre_anulacion_id UUID REFERENCES cierres_caja(id),
    ADD CONSTRAINT ck_pagos_anulado CHECK ((estado = 'Anulado') = (anulado_en IS NOT NULL)
        AND (anulado_en IS NULL) = (anulado_por IS NULL) AND (anulado_en IS NULL) = (anulado_motivo IS NULL));
-- Hasta ahora un cobro contaba en la sucursal del socio: los totales de antes no cambian.
UPDATE pagos p SET sucursal_id = s.sucursal_id FROM socios s WHERE s.usuario_id = p.socio_id;
CREATE INDEX idx_pagos_sucursal_fecha ON pagos (sucursal_id, fecha_transaccion);

ALTER TABLE movimientos_financieros
    ADD COLUMN venta_id UUID REFERENCES ventas_productos(id) ON DELETE SET NULL,
    ADD COLUMN anulado_en TIMESTAMP,
    ADD COLUMN anulado_por VARCHAR(150),
    ADD COLUMN anulado_motivo VARCHAR(255),
    ADD COLUMN cierre_id UUID REFERENCES cierres_caja(id),
    ADD COLUMN cierre_anulacion_id UUID REFERENCES cierres_caja(id),
    ADD CONSTRAINT ck_movimientos_anulado CHECK (
        (anulado_en IS NULL) = (anulado_por IS NULL) AND (anulado_en IS NULL) = (anulado_motivo IS NULL));
UPDATE movimientos_financieros m SET venta_id = v.id FROM ventas_productos v
 WHERE v.gimnasio_id = m.gimnasio_id AND m.categoria = 'Venta de productos'
   AND m.concepto = 'Venta de productos ' || v.numero_factura;
CREATE UNIQUE INDEX ux_movimientos_venta ON movimientos_financieros (venta_id) WHERE venta_id IS NOT NULL;
CREATE INDEX idx_movimientos_sucursal_fecha ON movimientos_financieros (sucursal_id, fecha_transaccion);

ALTER TABLE ventas_productos
    ADD COLUMN anulada_en TIMESTAMP,
    ADD COLUMN anulada_por VARCHAR(150),
    ADD COLUMN anulada_motivo VARCHAR(255),
    -- false: venta de antes de V39, sin constancia de qué salió del inventario.
    ADD COLUMN stock_devuelto BOOLEAN,
    ADD CONSTRAINT ck_ventas_anulada CHECK ((estado = 'Anulada') = (anulada_en IS NOT NULL)
        AND (anulada_en IS NULL) = (anulada_por IS NULL) AND (anulada_en IS NULL) = (anulada_motivo IS NULL)
        AND (anulada_en IS NULL) = (stock_devuelto IS NULL));

-- La membresía que cerró cada renovación: al anular el cobro vuelve esa.
ALTER TABLE membresias_socio
    ADD COLUMN anterior_id UUID REFERENCES membresias_socio(id) ON DELETE SET NULL,
    ADD COLUMN plan_pedido BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE membresias_socio m SET anterior_id = orden.anterior
  FROM (SELECT x.id, LAG(x.id) OVER w AS anterior, LAG(x.estado) OVER w AS estado_anterior
          FROM membresias_socio x JOIN pagos p ON p.id = x.pago_id
        WINDOW w AS (PARTITION BY x.socio_id ORDER BY p.fecha_transaccion, x.fecha_vencimiento)) orden
 WHERE orden.id = m.id AND orden.estado_anterior = 'Renovada';
CREATE INDEX idx_membresias_socio_anterior ON membresias_socio (anterior_id) WHERE anterior_id IS NOT NULL;
