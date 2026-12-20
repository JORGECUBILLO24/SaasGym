-- Recompensas por racha de asistencia (opcionales). El admin de cada gimnasio define, por
-- ejemplo, "15 días seguidos: 10 % en tu mensualidad". Sin reglas, la app solo muestra la
-- llama de la racha. La racha se calcula con las asistencias: no se guarda aparte.

CREATE TABLE recompensas_racha (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    dias INTEGER NOT NULL CHECK (dias BETWEEN 1 AND 365),
    titulo VARCHAR(80) NOT NULL,
    descripcion VARCHAR(300),
    tipo VARCHAR(20) NOT NULL CHECK (tipo IN ('DESCUENTO', 'PREMIO', 'MENSAJE')),
    porcentaje INTEGER CHECK (porcentaje IS NULL OR porcentaje BETWEEN 1 AND 100),
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- Un descuento siempre lleva su porcentaje.
    CHECK (tipo <> 'DESCUENTO' OR porcentaje IS NOT NULL)
);

-- Dos recompensas activas no pueden pedir los mismos días en un gimnasio.
CREATE UNIQUE INDEX uq_recompensas_racha_dias_activas
    ON recompensas_racha (gimnasio_id, dias) WHERE activa;
