-- El apartado de bienestar se separa en dos funciones independientes:
--   1. Objetivo físico: datos iniciales, objetivo y foto. El entrenador ve los datos (nunca
--      la foto) y arma la rutina con base en ese objetivo.
--   2. Comidas: foto del plato, cantidades que confirma el socio y calorías calculadas con la
--      base internacional USDA FoodData Central.
-- Las tablas de V14 (evaluación corporal y comidas sin ingredientes) se reemplazan: nunca
-- salieron a producción, así que no hay datos reales que migrar.
-- Las fotos NO se guardan: se analizan en memoria y se descartan.

DROP TABLE IF EXISTS registros_comida;
DROP TABLE IF EXISTS evaluaciones_corporales;

CREATE TABLE objetivos_fisicos (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    socio_id UUID NOT NULL REFERENCES socios(usuario_id) ON DELETE CASCADE,
    fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    objetivo VARCHAR(20) NOT NULL CHECK (objetivo IN ('BAJAR_PESO', 'GANAR_MUSCULO', 'CUERPO_ATLETICO')),
    -- Datos iniciales
    altura_cm DOUBLE PRECISION NOT NULL,
    peso_kg DOUBLE PRECISION NOT NULL,
    edad INTEGER NOT NULL,
    sexo VARCHAR(10) NOT NULL CHECK (sexo IN ('MASCULINO', 'FEMENINO')),
    actividad VARCHAR(20) NOT NULL,
    brazo_cm DOUBLE PRECISION,
    cintura_cm DOUBLE PRECISION,
    -- Resultados (fórmulas internacionales; la foto solo aporta una estimación visual)
    imc DOUBLE PRECISION NOT NULL,
    categoria_imc VARCHAR(80) NOT NULL,
    indice_cintura_altura DOUBLE PRECISION,
    grasa_corporal_pct DOUBLE PRECISION NOT NULL,
    metodo_grasa VARCHAR(10) NOT NULL CHECK (metodo_grasa IN ('RFM', 'FOTO', 'IMC')),
    grasa_foto_pct DOUBLE PRECISION,
    categoria_grasa VARCHAR(40) NOT NULL,
    masa_magra_kg DOUBLE PRECISION NOT NULL,
    metabolismo_basal_kcal INTEGER NOT NULL,
    gasto_diario_kcal INTEGER NOT NULL,
    calorias_objetivo_kcal INTEGER NOT NULL,
    proteina_g INTEGER NOT NULL,
    carbohidratos_g INTEGER NOT NULL,
    grasas_g INTEGER NOT NULL,
    con_foto BOOLEAN NOT NULL DEFAULT FALSE,
    -- Lo que la IA observó en la foto, en texto (JSON). Lo ve el entrenador; la foto no.
    analisis_foto TEXT
);

CREATE INDEX idx_objetivos_fisicos_socio
    ON objetivos_fisicos (gimnasio_id, socio_id, fecha DESC);

CREATE TABLE comidas_registradas (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    socio_id UUID NOT NULL REFERENCES socios(usuario_id) ON DELETE CASCADE,
    fecha DATE NOT NULL,
    creado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    nombre VARCHAR(120) NOT NULL,
    -- TRUE si el socio pesó la comida; FALSE si dio cantidades aproximadas.
    pesada BOOLEAN NOT NULL DEFAULT FALSE,
    con_foto BOOLEAN NOT NULL DEFAULT FALSE,
    calorias_kcal INTEGER NOT NULL,
    proteina_g DOUBLE PRECISION NOT NULL,
    carbohidratos_g DOUBLE PRECISION NOT NULL,
    grasas_g DOUBLE PRECISION NOT NULL
);

CREATE INDEX idx_comidas_registradas_socio_fecha
    ON comidas_registradas (gimnasio_id, socio_id, fecha);

CREATE TABLE comida_ingredientes (
    id UUID PRIMARY KEY,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    comida_id UUID NOT NULL REFERENCES comidas_registradas(id) ON DELETE CASCADE,
    orden INTEGER NOT NULL,
    nombre VARCHAR(120) NOT NULL,
    cantidad DOUBLE PRECISION NOT NULL,
    unidad VARCHAR(10) NOT NULL CHECK (unidad IN ('G', 'UNIDAD')),
    gramos DOUBLE PRECISION NOT NULL,
    calorias_kcal DOUBLE PRECISION NOT NULL,
    proteina_g DOUBLE PRECISION NOT NULL,
    carbohidratos_g DOUBLE PRECISION NOT NULL,
    grasas_g DOUBLE PRECISION NOT NULL,
    -- USDA: valores de FoodData Central. ESTIMADO: la base no tenía el alimento y se usó
    -- la estimación por 100 g de la IA.
    fuente VARCHAR(10) NOT NULL CHECK (fuente IN ('USDA', 'ESTIMADO')),
    referencia VARCHAR(200)
);

CREATE INDEX idx_comida_ingredientes_comida ON comida_ingredientes (comida_id);
