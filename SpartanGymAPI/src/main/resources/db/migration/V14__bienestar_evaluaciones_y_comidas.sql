-- Apartado de bienestar del socio: evaluación corporal y registro de comidas.
-- Las fotos NO se guardan: se analizan en memoria y se descartan. Aquí solo quedan las
-- medidas, los cálculos y las recomendaciones, para que el socio vea su avance.

CREATE TABLE evaluaciones_corporales (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    socio_id UUID NOT NULL REFERENCES socios(usuario_id) ON DELETE CASCADE,
    fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- Datos que ingresa el socio
    altura_cm DOUBLE PRECISION NOT NULL,
    peso_kg DOUBLE PRECISION NOT NULL,
    edad INTEGER NOT NULL,
    sexo VARCHAR(10) NOT NULL CHECK (sexo IN ('MASCULINO', 'FEMENINO')),
    actividad VARCHAR(20) NOT NULL,
    objetivo VARCHAR(20) NOT NULL,
    cintura_cm DOUBLE PRECISION,
    cuello_cm DOUBLE PRECISION,
    cadera_cm DOUBLE PRECISION,
    -- Cálculos con fórmulas internacionales (OMS, Mifflin-St Jeor, Marina de EE. UU.)
    imc DOUBLE PRECISION NOT NULL,
    categoria_imc VARCHAR(80) NOT NULL,
    indice_cintura_altura DOUBLE PRECISION,
    grasa_corporal_pct DOUBLE PRECISION,
    metabolismo_basal_kcal INTEGER NOT NULL,
    gasto_diario_kcal INTEGER NOT NULL,
    calorias_objetivo_kcal INTEGER NOT NULL,
    proteina_g INTEGER NOT NULL,
    grasas_g INTEGER NOT NULL,
    carbohidratos_g INTEGER NOT NULL,
    -- Recomendaciones: JSON con las listas que se muestran en la app
    con_foto BOOLEAN NOT NULL DEFAULT FALSE,
    origen_recomendaciones VARCHAR(10) NOT NULL CHECK (origen_recomendaciones IN ('IA', 'REGLAS')),
    recomendaciones TEXT NOT NULL
);

CREATE INDEX idx_evaluaciones_corporales_socio
    ON evaluaciones_corporales (gimnasio_id, socio_id, fecha DESC);

CREATE TABLE registros_comida (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    socio_id UUID NOT NULL REFERENCES socios(usuario_id) ON DELETE CASCADE,
    fecha DATE NOT NULL,
    creado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    platillo VARCHAR(200) NOT NULL,
    porcion VARCHAR(200),
    calorias_kcal INTEGER NOT NULL,
    proteina_g DOUBLE PRECISION NOT NULL,
    carbohidratos_g DOUBLE PRECISION NOT NULL,
    grasas_g DOUBLE PRECISION NOT NULL,
    veredicto VARCHAR(20) NOT NULL CHECK (veredicto IN ('ENCAJA', 'CON_MODERACION', 'NO_ENCAJA')),
    explicacion TEXT NOT NULL,
    confianza VARCHAR(10) NOT NULL CHECK (confianza IN ('ALTA', 'MEDIA', 'BAJA'))
);

CREATE INDEX idx_registros_comida_socio_fecha
    ON registros_comida (gimnasio_id, socio_id, fecha);
