-- V27 dejó a todos los gimnasios en NIO, también a los que cobraban en USD: la moneda que habían
-- elegido estaba en su configuración. Aquí se copia. Sin moneda guardada, o con otra que ya no se
-- ofrece, se quedan en NIO.
DO $$
DECLARE
    fila RECORD;
    guardada TEXT;
BEGIN
    FOR fila IN SELECT gimnasio_id, configuracion_json FROM configuracion_app WHERE id = 1 LOOP
        BEGIN
            -- La columna es texto y admite JSON que PostgreSQL no lee: jsonb rechaza números enormes, y json,
            -- el carácter \u0000, que aquí se toma por un espacio.
            guardada := replace(fila.configuracion_json, '\u0000', '\u0020')::json ->> 'currency';
            IF guardada IN ('NIO', 'USD') THEN
                UPDATE gimnasios SET moneda = guardada WHERE id = fila.gimnasio_id AND moneda <> guardada;
            END IF;
        EXCEPTION WHEN others THEN
            -- Una configuración ilegible no debe impedir que la API arranque para todos.
            RAISE NOTICE 'Configuración ilegible en el gimnasio %: se queda en NIO', fila.gimnasio_id;
        END;
    END LOOP;
END
$$;
