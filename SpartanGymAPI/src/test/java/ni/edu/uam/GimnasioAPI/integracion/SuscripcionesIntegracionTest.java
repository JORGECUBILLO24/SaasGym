package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Precio, vigencia, pagos e historial de cada gimnasio, vistos y movidos solo por la plataforma. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class SuscripcionesIntegracionTest extends SuscripcionesPostgresBase {

    // --- Precio ---

    @Test
    void elTotalEsLaBaseMasLosExtrasEnSuPropiaMoneda() throws Exception {
        UUID gimnasio = crearGimnasio();

        precio(gimnasio, "10.10", "USD", "[{\"nombre\":\" Pantalla \",\"monto\":2.25},{\"nombre\":\"Soporte\",\"monto\":0}]")
                .andExpect(status().isOk());

        JsonNode suscripcion = suscripcion(gimnasio);
        assertThat(monto(suscripcion, "precioBase")).isEqualByComparingTo("10.10");
        assertThat(monto(suscripcion, "total")).isEqualByComparingTo("12.35");
        assertThat(suscripcion.get("monedaCobro").asString()).isEqualTo("USD");
        assertThat(suscripcion.get("extras").get(0).get("nombre").asString()).isEqualTo("Pantalla");
        // La moneda con la que el gimnasio cobra a sus socios es otra cosa.
        assertThat(detalle(gimnasio).get("moneda").asString()).isEqualTo("NIO");
        // Poner precio no empieza a cobrar.
        assertThat(suscripcion.get("estado").asString()).isEqualTo("SIN_COBRO");

        precio(gimnasio, "10.10", "USD", "[]").andExpect(status().isOk());
        assertThat(monto(suscripcion(gimnasio), "total")).isEqualByComparingTo("10.10");
    }

    @Test
    void cadaCambioDePrecioQuedaEnElHistorialYRepetirloNo() throws Exception {
        UUID gimnasio = crearGimnasio();
        precio(gimnasio, "10", "USD", "[]").andExpect(status().isOk());
        precio(gimnasio, "12.5", "USD", "[{\"nombre\":\"Pantalla\",\"monto\":1}]").andExpect(status().isOk());
        precio(gimnasio, "12.50", "USD", "[{\"nombre\":\"Pantalla\",\"monto\":1.00}]").andExpect(status().isOk());

        List<JsonNode> cambios = eventos(gimnasio, "PRECIO_CAMBIADO");
        assertThat(cambios).hasSize(2);
        assertThat(cambios.get(0).get("autor").asString()).isEqualTo(plataforma.correo());
        assertThat(cambios.get(0).get("detalle").asString()).contains("10.00 USD", "13.50 USD", "Pantalla");
        assertThat(Instant.parse(cambios.get(0).get("fecha").asString())).isEqualTo(HOY.atTime(10, 0).atZone(MANAGUA).toInstant());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"precioBase\":-1,\"monedaCobro\":\"USD\",\"extras\":[]}",
            "{\"precioBase\":1.005,\"monedaCobro\":\"USD\",\"extras\":[]}",
            "{\"precioBase\":10000000000,\"monedaCobro\":\"USD\",\"extras\":[]}",
            "{\"precioBase\":1,\"monedaCobro\":\"EUR\",\"extras\":[]}",
            "{\"precioBase\":1,\"extras\":[]}",
            "{\"precioBase\":1,\"monedaCobro\":\"USD\"}",
            "{\"precioBase\":1,\"monedaCobro\":\"USD\",\"extras\":[null]}",
            "{\"precioBase\":1,\"monedaCobro\":\"USD\",\"extras\":[{\"nombre\":\"\",\"monto\":1}]}",
            "{\"precioBase\":1,\"monedaCobro\":\"USD\",\"extras\":[{\"nombre\":\"A\",\"monto\":-1}]}"})
    void unPrecioInvalidoSeRechaza(String cuerpo) throws Exception {
        UUID gimnasio = crearGimnasio();

        pedir(put(ruta(gimnasio, "/suscripcion/precio")).content(cuerpo), plataforma.token())
                .andExpect(status().isBadRequest());

        assertThat(monto(suscripcion(gimnasio), "total")).isEqualByComparingTo("0");
    }

    // --- Vigencia ---

    @Test
    void unGimnasioNuevoEmpiezaConTreintaDiasDePruebaYLaFechaSePuedeCambiar() throws Exception {
        UUID gimnasio = registrarGimnasio();

        JsonNode suscripcion = suscripcion(gimnasio);
        assertThat(suscripcion.get("estado").asString()).isEqualTo("PRUEBA");
        assertThat(suscripcion.get("enPrueba").asBoolean()).isTrue();
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusDays(30));
        assertThat(suscripcion.get("diasRestantes").asInt()).isEqualTo(30);
        assertThat(suscripcion.get("seSuspendeEl").asString()).isEqualTo(HOY.plusDays(34).toString());
        assertThat(tipos(gimnasio)).containsExactlyInAnyOrder("GIMNASIO_REGISTRADO", "ENLACE_GENERADO");

        vigencia(gimnasio, "PRUEBA", HOY.plusDays(45), false).andExpect(status().isOk())
                .andExpect(jsonPath("$.proximoCobro").value(HOY.plusDays(45).toString()))
                .andExpect(jsonPath("$.modalidad").value("PRUEBA"));
        assertThat(eventos(gimnasio, "VIGENCIA_CAMBIADA").get(0).get("detalle").asString())
                .matches("(Pagado|En prueba) hasta el 24/04/2027 \\(antes: (pagado|en prueba) hasta el 09/04/2027\\)\\.");
    }

    @Test
    void laPruebaQueTerminaAvisaVenceYSuspendeConElMismoCalendario() throws Exception {
        UUID gimnasio = registrarGimnasio();
        LocalDate fin = HOY.plusDays(30);

        es(fin.minusDays(7));
        assertThat(estado(gimnasio)).isEqualTo("POR_VENCER");
        assertThat(suscripcion(gimnasio).get("enPrueba").asBoolean()).isTrue();
        es(fin.plusDays(3));
        assertThat(estado(gimnasio)).isEqualTo("VENCIDO");
        es(fin.plusDays(4));
        assertThat(estado(gimnasio)).isEqualTo("SUSPENDIDO_POR_PAGO");
    }

    @Test
    void deSinCobroACobroYDeVuelta() throws Exception {
        UUID gimnasio = crearGimnasio();
        assertThat(estado(gimnasio)).isEqualTo("SIN_COBRO");
        assertThat(vence(gimnasio)).isNull();

        vigencia(gimnasio, "COBRO", HOY.plusDays(20), false).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("AL_DIA"));
        vigencia(gimnasio, "SIN_COBRO", null, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("SIN_COBRO"))
                .andExpect(jsonPath("$.proximoCobro").isEmpty())
                .andExpect(jsonPath("$.diasRestantes").isEmpty());

        assertThat(eventos(gimnasio, "VIGENCIA_CAMBIADA")).hasSize(2);
        // Guardar lo mismo no agrega nada.
        vigencia(gimnasio, "SIN_COBRO", null, false).andExpect(status().isOk());
        assertThat(eventos(gimnasio, "VIGENCIA_CAMBIADA")).hasSize(2);
    }

    @Test
    void fijarLaFechaQueYaTieneLaProtegeDeAnularUnPagoAnterior() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        String pago = pagar(gimnasio, 2).get("pago").get("id").asString();
        LocalDate vence = HOY.plusMonths(2);

        vigencia(gimnasio, "COBRO", vence, false).andExpect(status().isOk());
        vigencia(gimnasio, "COBRO", vence, false).andExpect(status().isOk());
        // Se anota una vez: repetirla no dice nada nuevo.
        assertThat(eventos(gimnasio, "VIGENCIA_CAMBIADA")).hasSize(2);
        assertThat(eventos(gimnasio, "VIGENCIA_CAMBIADA").get(0).get("detalle").asString()).contains("no cambia", "10/05/2027");

        anular(gimnasio, pago, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.suscripcion.proximoCobro").value(vence.toString()));
    }

    /** Corregir la fecha de un suspendido no le regala otros 30 días antes de la baja. */
    @Test
    void corregirLaFechaDeUnSuspendidoNoReiniciaLaCuentaParaLaBaja() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);

        es(HOY.plusDays(20));
        vigencia(gimnasio, "COBRO", HOY.minusDays(2), false).andExpect(status().isOk())
                .andExpect(jsonPath("$.suspendidoDesde").value(HOY.plusDays(4).toString()));

        es(HOY.plusDays(4 + 29));
        assertThat(suscripcion(gimnasio).get("porDarDeBaja").asBoolean()).isFalse();
        es(HOY.plusDays(4 + 30));
        assertThat(suscripcion(gimnasio).get("porDarDeBaja").asBoolean()).isTrue();
    }

    @Test
    void unaVigenciaSinSentidoSeRechaza() throws Exception {
        UUID gimnasio = crearGimnasio();

        vigencia(gimnasio, "COBRO", null, false).andExpect(status().isBadRequest());
        vigencia(gimnasio, "PRUEBA", null, false).andExpect(status().isBadRequest());
        vigencia(gimnasio, "SIN_COBRO", HOY, false).andExpect(status().isBadRequest());
        vigencia(gimnasio, "COBRO", HOY.plusYears(6), false).andExpect(status().isBadRequest());
        vigencia(gimnasio, "COBRO", HOY.minusYears(2), true).andExpect(status().isBadRequest());
        vigencia(gimnasio, "OTRA", HOY, false).andExpect(status().isBadRequest());
        assertThat(estado(gimnasio)).isEqualTo("SIN_COBRO");
    }

    @Test
    void unaFechaQueSuspendeYaMismoPideConfirmarlo() throws Exception {
        UUID gimnasio = crearGimnasio();

        vigencia(gimnasio, "COBRO", HOY.minusDays(3), false).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("VENCIDO"));
        vigencia(gimnasio, "COBRO", HOY.minusDays(60), false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONFIRMAR_SUSPENSION"));
        assertThat(vence(gimnasio)).isEqualTo(HOY.minusDays(3));

        vigencia(gimnasio, "COBRO", HOY.minusDays(60), true).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("SUSPENDIDO_POR_PAGO"))
                // Dejó de trabajar hoy, no hace 56 días: todavía no toca darlo de baja.
                .andExpect(jsonPath("$.suspendidoDesde").value(HOY.toString()))
                .andExpect(jsonPath("$.porDarDeBaja").value(false));
        es(HOY.plusDays(30));
        assertThat(suscripcion(gimnasio).get("porDarDeBaja").asBoolean()).isTrue();
    }

    @Test
    void aLosTreintaDiasSuspendidoSeMarcaPorDarDeBajaYNoSeBorraNada() throws Exception {
        UUID gimnasio = crearGimnasio();
        UUID socio = socio(gimnasio, "Socio");
        conCobroHasta(gimnasio, HOY);

        es(HOY.plusDays(4 + 29));
        assertThat(deLaLista(gimnasio).get("suscripcion").get("porDarDeBaja").asBoolean()).isFalse();
        es(HOY.plusDays(4 + 30));
        assertThat(deLaLista(gimnasio).get("suscripcion").get("porDarDeBaja").asBoolean()).isTrue();
        assertThat(detalle(gimnasio).get("suscripcion").get("suspendidoDesde").asString()).isEqualTo(HOY.plusDays(4).toString());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM socios WHERE usuario_id = ?", Integer.class, socio)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT activo FROM gimnasios WHERE id = ?", Boolean.class, gimnasio)).isTrue();
    }

    // --- Días de regalo ---

    @Test
    void losDiasSeSumanAlVencimientoYElDobleClicNoLosDuplica() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY.plusDays(2));
        UUID clave = UUID.randomUUID();

        dias(gimnasio, clave, 5).andExpect(status().isOk());
        dias(gimnasio, clave, 5).andExpect(status().isOk());
        dias(gimnasio, clave, 6).andExpect(status().isConflict());

        assertThat(vence(gimnasio)).isEqualTo(HOY.plusDays(7));
        assertThat(eventos(gimnasio, "DIAS_AGREGADOS")).hasSize(1);
    }

    @Test
    void losDiasDeUnSuspendidoCuentanDesdeHoyYLoReactivan() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();

        dias(gimnasio, UUID.randomUUID(), 5).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("POR_VENCER"))
                .andExpect(jsonPath("$.proximoCobro").value(HOY.plusDays(10).toString()));
        assertThat(tipos(gimnasio)).contains("SUSPENDIDO_POR_PAGO", "REACTIVADO_POR_PAGO");
    }

    @Test
    void sinCobroNoHayDiasQueDarYSusLimitesSeRespetan() throws Exception {
        UUID gimnasio = crearGimnasio();
        dias(gimnasio, UUID.randomUUID(), 5).andExpect(status().isConflict());

        conCobroHasta(gimnasio, HOY);
        dias(gimnasio, UUID.randomUUID(), 0).andExpect(status().isBadRequest());
        dias(gimnasio, UUID.randomUUID(), 366).andExpect(status().isBadRequest());
        assertThat(vence(gimnasio)).isEqualTo(HOY);
    }

    // --- Pagos ---

    @Test
    void elPagoExtiendeDesdeElVencimientoAunqueYaHayaVencido() throws Exception {
        UUID gimnasio = crearGimnasio();
        precio(gimnasio, "10", "USD", "[]");
        conCobroHasta(gimnasio, HOY);

        es(HOY.plusDays(3));
        JsonNode respuesta = pagar(gimnasio, 1);

        assertThat(respuesta.get("suscripcion").get("proximoCobro").asString()).isEqualTo("2027-04-10");
        assertThat(respuesta.get("suscripcion").get("estado").asString()).isEqualTo("AL_DIA");
        JsonNode pago = respuesta.get("pago");
        assertThat(monto(pago, "monto")).isEqualByComparingTo("11.50");
        assertThat(pago.get("moneda").asString()).isEqualTo("USD");
        assertThat(pago.get("metodo").asString()).isEqualTo("Transferencia");
        assertThat(pago.get("registradoPor").asString()).isEqualTo(plataforma.correo());
        assertThat(pago.get("anulado").asBoolean()).isFalse();
        assertThat(detalle(gimnasio).get("pagos")).hasSize(1);
        // No estaba suspendido: no hay nada que reactivar.
        assertThat(tipos(gimnasio)).contains("PAGO_REGISTRADO").doesNotContain("REACTIVADO_POR_PAGO");
    }

    @Test
    void elPagoDeUnSuspendidoLoReactivaDesdeHoy() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        assertThat(estado(gimnasio)).isEqualTo("SUSPENDIDO_POR_PAGO");

        pagar(gimnasio, 1);

        assertThat(estado(gimnasio)).isEqualTo("AL_DIA");
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusDays(5).plusMonths(1));
        List<JsonNode> historial = eventos(gimnasio, null);
        assertThat(historial).extracting(evento -> evento.get("tipo").asString())
                .containsExactly("REACTIVADO_POR_PAGO", "PAGO_REGISTRADO", "SUSPENDIDO_POR_PAGO", "VIGENCIA_CAMBIADA");
        // Se suspendió solo, a medianoche de Managua, sin que nadie lo hiciera.
        assertThat(historial.get(2).get("autor").isNull()).isTrue();
        assertThat(Instant.parse(historial.get(2).get("fecha").asString()))
                .isEqualTo(HOY.plusDays(4).atStartOfDay(MANAGUA).toInstant());
    }

    @Test
    void elPrimerPagoDeUnoSinCobroEmpiezaHoyYElDeUnaPruebaSeSumaAlFinal() throws Exception {
        UUID sinCobro = crearGimnasio();
        pagar(sinCobro, 2);
        assertThat(vence(sinCobro)).isEqualTo(HOY.plusMonths(2));
        assertThat(suscripcion(sinCobro).get("modalidad").asString()).isEqualTo("COBRO");

        UUID enPrueba = registrarGimnasio();
        pagar(enPrueba, 1);
        assertThat(vence(enPrueba)).isEqualTo(HOY.plusDays(30).plusMonths(1));
        assertThat(suscripcion(enPrueba).get("enPrueba").asBoolean()).isFalse();
    }

    @Test
    void elPagoNoQuitaLaSuspensionManual() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        suspenderAMano(gimnasio, false);

        pagar(gimnasio, 1);

        JsonNode fila = deLaLista(gimnasio);
        assertThat(fila.get("suspendidoManual").asBoolean()).isTrue();
        assertThat(fila.get("activo").asBoolean()).isFalse();
        assertThat(fila.get("suscripcion").get("estado").asString()).isEqualTo("AL_DIA");
        entrar(gimnasio, conClave(gimnasio, "ROLE_ADMIN"), CLAVE).andExpect(status().isForbidden());

        suspenderAMano(gimnasio, true);
        entrar(gimnasio, conClave(gimnasio, "ROLE_ADMIN"), CLAVE).andExpect(status().isOk());
        assertThat(tipos(gimnasio)).contains("SUSPENDIDO_MANUAL", "REACTIVADO_MANUAL");
    }

    @ParameterizedTest
    @ValueSource(strings = {"pago", "dias", "sin cobro"})
    void siSigueSuspendidoAManoElHistorialLoDice(String como) throws Exception {
        UUID conLasDos = gimnasioSuspendidoPorPago();
        suspenderAMano(conLasDos, false);
        es(HOY);
        UUID soloPorPago = gimnasioSuspendidoPorPago();

        for (UUID gimnasio : List.of(conLasDos, soloPorPago)) {
            switch (como) {
                case "pago" -> pagar(gimnasio, 1);
                case "dias" -> dias(gimnasio, UUID.randomUUID(), 5).andExpect(status().isOk());
                default -> vigencia(gimnasio, "SIN_COBRO", null, false).andExpect(status().isOk());
            }
        }

        assertThat(eventos(conLasDos, "REACTIVADO_POR_PAGO").get(0).get("detalle").asString())
                .contains("Sigue suspendido por la plataforma");
        assertThat(eventos(soloPorPago, "REACTIVADO_POR_PAGO").get(0).get("detalle").isNull()).isTrue();
    }

    @Test
    void reactivarAManoNoQuitaLaSuspensionPorPago() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        suspenderAMano(gimnasio, false);
        suspenderAMano(gimnasio, true);

        assertThat(estado(gimnasio)).isEqualTo("SUSPENDIDO_POR_PAGO");
        entrar(gimnasio, conClave(gimnasio, "ROLE_ADMIN"), CLAVE).andExpect(status().isForbidden());
    }

    @Test
    void elDobleClicDevuelveElMismoPago() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        UUID clave = UUID.randomUUID();
        String cuerpo = pagoJson(clave, HOY, "11.50", 1);

        String primero = json(pagar(gimnasio, cuerpo).andExpect(status().isCreated())).get("pago").get("id").asString();
        pagar(gimnasio, cuerpo).andExpect(status().isOk()).andExpect(jsonPath("$.pago.id").value(primero));
        // El mismo monto escrito de otra forma sigue siendo el mismo pago.
        pagar(gimnasio, pagoJson(clave, HOY, "11.5", 1)).andExpect(status().isOk());

        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(1));
        assertThat(eventos(gimnasio, "PAGO_REGISTRADO")).hasSize(1);
        for (String otro : List.of(pagoJson(clave, HOY, "12", 1), pagoJson(clave, HOY, "11.50", 2),
                pagoJson(clave, HOY.minusDays(1), "11.50", 1), cuerpo.replace("Transferencia", "Efectivo"),
                cuerpo.replace("Prueba", "Otra nota"))) {
            pagar(gimnasio, otro).andExpect(status().isConflict());
        }
        assertThat(detalle(gimnasio).get("pagos")).hasSize(1);
    }

    @Test
    void laMismaClaveEnOtroGimnasioEsOtroPago() throws Exception {
        UUID uno = crearGimnasio();
        UUID otro = crearGimnasio();
        String cuerpo = pagoJson(UUID.randomUUID(), HOY, "11.50", 1);

        pagar(uno, cuerpo).andExpect(status().isCreated());
        pagar(otro, cuerpo).andExpect(status().isCreated());

        assertThat(detalle(uno).get("pagos")).hasSize(1);
        assertThat(detalle(otro).get("pagos")).hasSize(1);
    }

    @Test
    void variosClicsALaVezDejanUnSoloPago() throws Exception {
        UUID gimnasio = crearGimnasio();
        String cuerpo = pagoJson(UUID.randomUUID(), HOY, "11.50", 1);

        Map<Integer, Integer> respuestas = aLaVez(6, i -> pagar(gimnasio, cuerpo).andReturn().getResponse().getStatus());

        assertThat(respuestas).isEqualTo(Map.of(201, 1, 200, 5));
        assertThat(detalle(gimnasio).get("pagos")).hasSize(1);
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(1));
    }

    @Test
    void pagosDistintosALaVezCuentanTodos() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);

        aLaVez(4, i -> pagar(gimnasio, pagoJson(UUID.randomUUID(), HOY, "11.50", 1)).andReturn().getResponse().getStatus());

        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(4));
    }

    @Test
    void anularYPagarALaVezNoSePisan() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        List<String> malos = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            malos.add(pagar(gimnasio, 1).get("pago").get("id").asString());
        }

        // Cada pago malo se anula dos veces a la vez, mientras entran dos buenos.
        Map<Integer, Integer> respuestas = aLaVez(10, i -> (i < 8 ? anular(gimnasio, malos.get(i / 2), false)
                : pagar(gimnasio, pagoJson(UUID.randomUUID(), HOY, "11.50", 1))).andReturn().getResponse().getStatus());

        assertThat(respuestas).isEqualTo(Map.of(200, 8, 201, 2));
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(2));
        assertThat(eventos(gimnasio, "PAGO_ANULADO")).hasSize(4);
    }

    /** PostgreSQL no guarda el carácter nulo: es un dato inválido, no un registro repetido. */
    @Test
    void elCaracterNuloEsUnDatoInvalido() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        String pago = pagar(gimnasio, 1).get("pago").get("id").asString();
        String nulo = "a\\u0000b";

        precio(gimnasio, "1", "USD", "[{\"nombre\":\"" + nulo + "\",\"monto\":1}]").andExpect(status().isBadRequest());
        pagar(gimnasio, pagoJson(UUID.randomUUID(), HOY, "1", 1).replace("Prueba", nulo)).andExpect(status().isBadRequest());
        pedir(post(ruta(gimnasio, "/suscripcion/dias")).content("{\"clave\":\"%s\",\"dias\":1,\"nota\":\"%s\"}"
                .formatted(UUID.randomUUID(), nulo)), plataforma.token()).andExpect(status().isBadRequest());
        pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/anular")).content("{\"motivo\":\"" + nulo + "\"}"),
                plataforma.token()).andExpect(status().isBadRequest());

        // Un salto de línea sí vale.
        pagar(gimnasio, pagoJson(UUID.randomUUID(), HOY, "1", 1).replace("Prueba", "uno\\ndos")).andExpect(status().isCreated());
    }

    @Test
    void unPagoInvalidoSeRechaza() throws Exception {
        UUID gimnasio = crearGimnasio();
        UUID clave = UUID.randomUUID();
        String bueno = pagoJson(clave, HOY, "11.50", 1);

        for (String malo : List.of(
                pagoJson(clave, HOY.plusDays(1), "11.50", 1), pagoJson(clave, HOY.minusYears(2), "11.50", 1),
                pagoJson(clave, HOY, "0", 1), pagoJson(clave, HOY, "-5", 1), pagoJson(clave, HOY, "1.005", 1),
                pagoJson(clave, HOY, "11.50", 0), pagoJson(clave, HOY, "11.50", 25),
                bueno.replace("Transferencia", "Trueque"), bueno.replace("Prueba", "x".repeat(301)),
                bueno.replace("\"" + clave + "\"", "null"))) {
            pagar(gimnasio, malo).andExpect(status().isBadRequest());
        }
        assertThat(detalle(gimnasio).get("pagos")).isEmpty();
        assertThat(estado(gimnasio)).isEqualTo("SIN_COBRO");
    }

    // --- Anular ---

    @Test
    void anularUnPagoRecalculaYDejaQuienCuandoYPorQue() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        String malAnotado = pagar(gimnasio, 6).get("pago").get("id").asString();
        pagar(gimnasio, 1);
        dias(gimnasio, UUID.randomUUID(), 3).andExpect(status().isOk());
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(7).plusDays(3));

        anular(gimnasio, malAnotado, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.pago.anulado").value(true))
                .andExpect(jsonPath("$.pago.anuladoPor").value(plataforma.correo()))
                .andExpect(jsonPath("$.pago.anuladoMotivo").value("Se anotó mal"))
                .andExpect(jsonPath("$.suscripcion.proximoCobro").value(HOY.plusMonths(1).plusDays(3).toString()));

        // Repetirlo no vuelve a restar ni agrega otra línea.
        anular(gimnasio, malAnotado, false).andExpect(status().isOk());
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(1).plusDays(3));
        assertThat(detalle(gimnasio).get("pagos")).hasSize(2);
        assertThat(eventos(gimnasio, "PAGO_ANULADO")).singleElement()
                .satisfies(evento -> assertThat(evento.get("detalle").asString()).contains("Motivo: Se anotó mal. ")
                        .containsPattern("mal\\. (Pagado|En prueba|Sin cobro)"));
    }

    @Test
    void anularUnPagoQueDejaSuspendidoPideConfirmarlo() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        String pago = pagar(gimnasio, 1).get("pago").get("id").asString();
        es(HOY.plusDays(20));

        String aviso = json(anular(gimnasio, pago, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONFIRMAR_SUSPENSION"))).get("detail").asString();
        assertThat(aviso).contains("registra primero el correcto y después anula este");
        // Al fijar una fecha no hay ningún pago que corregir.
        assertThat(json(vigencia(gimnasio, "COBRO", HOY, false).andExpect(status().isConflict())).get("detail").asString())
                .doesNotContain("anula");
        assertThat(estado(gimnasio)).isEqualTo("AL_DIA");
        assertThat(detalle(gimnasio).get("pagos").get(0).get("anulado").asBoolean()).isFalse();

        anular(gimnasio, pago, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.suscripcion.estado").value("SUSPENDIDO_POR_PAGO"))
                // Los 30 días para la baja empiezan ahora: hasta hoy estuvo trabajando.
                .andExpect(jsonPath("$.suscripcion.suspendidoDesde").value(HOY.plusDays(20).toString()));
    }

    @Test
    void repetirLaClaveDeUnPagoAnuladoNoLoVuelveACrear() throws Exception {
        UUID gimnasio = crearGimnasio();
        String cuerpo = pagoJson(UUID.randomUUID(), HOY, "11.50", 1);
        String pago = json(pagar(gimnasio, cuerpo)).get("pago").get("id").asString();
        anular(gimnasio, pago, false).andExpect(status().isOk());

        pagar(gimnasio, cuerpo).andExpect(status().isOk()).andExpect(jsonPath("$.pago.anulado").value(true));

        assertThat(estado(gimnasio)).isEqualTo("SIN_COBRO");
        assertThat(detalle(gimnasio).get("pagos")).hasSize(1);
    }

    @Test
    void unPagoSoloSeAnulaDesdeSuGimnasioYConMotivo() throws Exception {
        UUID gimnasio = crearGimnasio();
        String pago = pagar(gimnasio, 1).get("pago").get("id").asString();

        anular(crearGimnasio(), pago, true).andExpect(status().isNotFound());
        anular(gimnasio, UUID.randomUUID().toString(), true).andExpect(status().isNotFound());
        pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/anular")).content("{\"motivo\":\"  \"}"), plataforma.token())
                .andExpect(status().isBadRequest());

        assertThat(detalle(gimnasio).get("pagos").get(0).get("anulado").asBoolean()).isFalse();
    }

    // --- Lista, detalle y resumen ---

    @Test
    void elDetalleTraeSoloCifrasDeSuGimnasio() throws Exception {
        UUID gimnasio = crearGimnasio();
        UUID otro = crearGimnasio();
        String marca = "Zz" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("UPDATE gimnasios SET correo = 'contacto@integracion.test', telefono = '88880000' WHERE id = ?", gimnasio);
        // 31 de enero a las 20:00 de Managua: en la hora del servidor puede ser ya 1 de febrero.
        alta(socio(gimnasio, marca), LocalDateTime.of(2027, 1, 31, 20, 0));
        alta(socio(gimnasio, marca), LocalDateTime.of(2027, 3, 1, 0, 0));
        alta(socio(gimnasio, marca), LocalDateTime.of(2026, 3, 31, 23, 59));
        alta(socio(otro, marca), LocalDateTime.of(2027, 3, 1, 8, 0));
        pagar(otro, 1);
        jdbc.update("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago, estado) VALUES (?, ?, 98765.43, 'Efectivo', 'Confirmado')",
                gimnasio, socio(gimnasio, marca));

        JsonNode detalle = detalle(gimnasio);

        assertThat(detalle.propertyNames()).containsExactlyInAnyOrder("id", "nombre", "slug", "moneda", "activo", "suspendidoManual",
                "fechaAlta", "sucursales", "sociosRegistrados", "sociosConAccesoHoy", "ultimaActividad", "correo", "telefono",
                "sociosNuevosPorMes", "suscripcion", "pagos", "historial", "plan", "numero");
        assertThat(detalle.get("correo").asString()).isEqualTo("contacto@integracion.test");
        assertThat(detalle.get("telefono").asString()).isEqualTo("88880000");
        assertThat(detalle.get("pagos")).isEmpty();
        assertThat(detalle.get("historial")).isEmpty();
        JsonNode meses = detalle.get("sociosNuevosPorMes");
        assertThat(meses).hasSize(12);
        assertThat(meses.get(0).get("mes").asString()).isEqualTo("2026-04");
        assertThat(meses.get(11).get("mes").asString()).isEqualTo("2027-03");
        assertThat(cantidad(meses, "2027-01")).isEqualTo(1);
        assertThat(cantidad(meses, "2027-02")).isZero();
        assertThat(cantidad(meses, "2027-03")).isEqualTo(1);
        assertThat(detalle.toString()).doesNotContain(marca, "98765");
    }

    @Test
    void elHistorialJuntaLosEnlacesSinDecirParaQuienNiElEnlace() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta admin = crearCuenta(gimnasio, "ROLE_ADMIN");
        String enlace = json(pedir(post(ruta(gimnasio, "/administradores/" + admin.id() + "/enlace-acceso")), plataforma.token())
                .andExpect(status().isOk())).get("enlace").asString();

        JsonNode evento = eventos(gimnasio, "ENLACE_GENERADO").get(0);

        assertThat(evento.get("autor").asString()).isEqualTo(plataforma.correo());
        assertThat(evento.toString()).doesNotContain(admin.correo(), enlace, enlace.replaceAll(".*token=([^&]+).*", "$1"));
        // Tiene su propia tabla: no se guarda dos veces.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM plataforma_eventos WHERE gimnasio_id = ?", Integer.class, gimnasio)).isZero();
    }

    @Test
    void laSuspensionEnCursoSaleEnElHistorialAunqueNadieLaHayaAnotado() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();

        assertThat(eventos(gimnasio, "SUSPENDIDO_POR_PAGO")).singleElement()
                .satisfies(evento -> assertThat(evento.get("autor").isNull()).isTrue());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM plataforma_eventos WHERE gimnasio_id = ? AND tipo = 'SUSPENDIDO_POR_PAGO'",
                Integer.class, gimnasio)).isZero();
    }

    @Test
    void elResumenSeparaLasMonedasYCuentaSoloAQuienTocaCobrar() throws Exception {
        JsonNode antes = resumen();
        UUID alDia = conPrecio("10", "USD", HOY.plusDays(40));
        conPrecio("5.50", "USD", HOY.plusDays(7));
        conPrecio("100", "NIO", HOY.minusDays(3));
        conPrecio("7", "USD", HOY.minusDays(4));
        UUID aMano = conPrecio("9", "USD", HOY.plusDays(2));
        suspenderAMano(aMano, false);
        UUID enPrueba = crearGimnasio();
        precio(enPrueba, "30", "USD", "[]");
        vigencia(enPrueba, "PRUEBA", HOY.plusDays(1), false).andExpect(status().isOk());
        UUID sinCobro = crearGimnasio();
        precio(sinCobro, "50", "NIO", "[]");
        UUID paraBaja = conPrecio("8", "USD", HOY.minusDays(4));
        jdbc.update("UPDATE suscripciones SET vence_el = ?, vigencia_cambiada_en = ? WHERE gimnasio_id = ?",
                HOY.minusDays(34), java.sql.Timestamp.from(HOY.minusDays(60).atStartOfDay(MANAGUA).toInstant()), paraBaja);

        JsonNode despues = resumen();

        // Al día, por vencer, vencido en margen, en prueba y sin cobro. Fuera los tres suspendidos.
        assertThat(sube(antes, despues, "gimnasiosActivos")).isEqualTo(5);
        assertThat(sube(antes, despues, "cobrosPorVencer")).isEqualTo(2);
        assertThat(sube(antes, despues, "cobrosVencidos")).isEqualTo(1);
        assertThat(sube(antes, despues, "suspendidosPorPago")).isEqualTo(2);
        assertThat(sube(antes, despues, "porDarDeBaja")).isEqualTo(1);
        assertThat(ingreso(despues, "USD").subtract(ingreso(antes, "USD"))).isEqualByComparingTo("15.50");
        assertThat(ingreso(despues, "NIO").subtract(ingreso(antes, "NIO"))).isEqualByComparingTo("100");
        assertThat(monto(deLaLista(alDia).get("suscripcion"), "total")).isEqualByComparingTo("10");
    }

    @Test
    void losSociosConAccesoDelResumenNoCuentanLosDeUnSuspendido() throws Exception {
        long antes = resumen().get("sociosConAcceso").asLong();
        UUID activo = crearGimnasio();
        UUID suspendido = crearGimnasio();
        conMembresia(activo);
        conMembresia(suspendido);
        vigencia(suspendido, "COBRO", HOY.minusDays(10), true).andExpect(status().isOk());

        assertThat(resumen().get("sociosConAcceso").asLong() - antes).isEqualTo(1);
        assertThat(deLaLista(suspendido).get("sociosConAccesoHoy").asInt()).isEqualTo(1);
    }

    // --- Quién puede ---

    @Test
    void nadieFueraDeLaPlataformaVeNiTocaUnaSuscripcion() throws Exception {
        UUID gimnasio = crearGimnasio();
        String pago = pagar(gimnasio, 1).get("pago").get("id").asString();
        LocalDate vence = vence(gimnasio);

        for (String rol : List.of("ROLE_ADMIN", "ROLE_SUPERADMIN", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SOCIO")) {
            String token = crearCuenta(gimnasio, rol).token();
            pedir(get("/api/plataforma/resumen"), token).andExpect(status().isForbidden());
            pedir(get(ruta(gimnasio, "")), token).andExpect(status().isForbidden());
            pedir(put(ruta(gimnasio, "/suscripcion/precio")).content("{\"precioBase\":0,\"monedaCobro\":\"USD\",\"extras\":[]}"), token)
                    .andExpect(status().isForbidden());
            pedir(put(ruta(gimnasio, "/suscripcion/vigencia")).content("{\"modalidad\":\"SIN_COBRO\"}"), token)
                    .andExpect(status().isForbidden());
            pedir(post(ruta(gimnasio, "/suscripcion/dias")).content("{\"clave\":\"%s\",\"dias\":30}".formatted(UUID.randomUUID())), token)
                    .andExpect(status().isForbidden());
            pedir(post(ruta(gimnasio, "/suscripcion/pagos")).content(pagoJson(UUID.randomUUID(), HOY, "1", 1)), token)
                    .andExpect(status().isForbidden());
            pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/anular")).content("{\"motivo\":\"x\"}"), token)
                    .andExpect(status().isForbidden());
        }
        assertThat(vence(gimnasio)).isEqualTo(vence);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void laPlataformaYLoQueNoExisteNoTienenSuscripcion(boolean esLaPlataforma) throws Exception {
        UUID id = esLaPlataforma ? Gimnasio.PLATAFORMA_ID : UUID.randomUUID();

        pedir(get(ruta(id, "")), plataforma.token()).andExpect(status().isNotFound());
        precio(id, "1", "USD", "[]").andExpect(status().isNotFound());
        vigencia(id, "COBRO", HOY.minusDays(30), true).andExpect(status().isNotFound());
        dias(id, UUID.randomUUID(), 1).andExpect(status().isNotFound());
        pagar(id, pagoJson(UUID.randomUUID(), HOY, "1", 1)).andExpect(status().isNotFound());
        anular(id, UUID.randomUUID().toString(), true).andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM suscripciones WHERE gimnasio_id = ?", Integer.class, id)).isZero();
    }

    @Test
    void loQueSeHaceConUnGimnasioNoTocaAOtro() throws Exception {
        UUID uno = crearGimnasio();
        UUID otro = crearGimnasio();
        precio(otro, "3", "NIO", "[{\"nombre\":\"Extra\",\"monto\":1}]");
        conCobroHasta(otro, HOY.plusDays(15));

        precio(uno, "10", "USD", "[]");
        conCobroHasta(uno, HOY);
        pagar(uno, 3);
        dias(uno, UUID.randomUUID(), 3);

        JsonNode suscripcion = suscripcion(otro);
        assertThat(suscripcion.get("proximoCobro").asString()).isEqualTo(HOY.plusDays(15).toString());
        assertThat(monto(suscripcion, "total")).isEqualByComparingTo("4");
        assertThat(suscripcion.get("monedaCobro").asString()).isEqualTo("NIO");
        assertThat(tipos(otro)).containsExactlyInAnyOrder("PRECIO_CAMBIADO", "VIGENCIA_CAMBIADA");
        assertThat(detalle(otro).get("pagos")).isEmpty();
    }

    private interface Tarea {
        int correr(int numero) throws Exception;
    }

    /** Cuántas veces salió cada respuesta. */
    private Map<Integer, Integer> aLaVez(int hilos, Tarea tarea) throws Exception {
        ExecutorService ejecutor = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<Integer>> pendientes = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                int numero = i;
                pendientes.add(ejecutor.submit(() -> {
                    salida.await();
                    return tarea.correr(numero);
                }));
            }
            salida.countDown();
            Map<Integer, Integer> respuestas = new TreeMap<>();
            for (Future<Integer> pendiente : pendientes) {
                respuestas.merge(pendiente.get(30, TimeUnit.SECONDS), 1, Integer::sum);
            }
            return respuestas;
        } finally {
            ejecutor.shutdownNow();
        }
    }

    private UUID registrarGimnasio() throws Exception {
        String sufijo = UUID.randomUUID().toString().replace("-", "");
        return UUID.fromString(json(pedir(post("/api/plataforma/gimnasios").content("""
                {"nombreComercial":"Alta %1$s","correo":"contacto@integracion.test","telefono":"88880000","slug":"alta-%1$s",
                 "administrador":{"nombres":"Ana","apellidos":"Dueña","correo":"dueno-%1$s@integracion.test"},
                 "sucursalPrincipal":{"nombre":"Principal","ubicacion":"Managua","capacidad":50,
                                      "horarioApertura":"06:00","horarioCierre":"22:00"}}
                """.formatted(sufijo)), plataforma.token()).andExpect(status().isCreated())).get("gimnasioId").asString());
    }

    private UUID conPrecio(String base, String moneda, LocalDate vence) throws Exception {
        UUID gimnasio = crearGimnasio();
        precio(gimnasio, base, moneda, "[]").andExpect(status().isOk());
        conCobroHasta(gimnasio, vence);
        return gimnasio;
    }

    private void suspenderAMano(UUID gimnasio, boolean activo) throws Exception {
        pedir(patch(ruta(gimnasio, "/estado")).content("{\"activo\":" + activo + "}"), plataforma.token()).andExpect(status().isOk());
    }

    /** La hora de alta del socio, dada en Managua y guardada como la guarda la API: en la zona del servidor. */
    private void alta(UUID socio, LocalDateTime enManagua) {
        jdbc.update("UPDATE usuarios SET fecha_creacion = ? WHERE id = ?",
                enManagua.atZone(MANAGUA).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime(), socio);
    }

    private void conMembresia(UUID gimnasio) {
        UUID socio = socio(gimnasio, "Socio");
        jdbc.update("UPDATE socios SET estado_acceso = 'Activo' WHERE usuario_id = ?", socio);
        Integer tipo = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, 'Plan', 30, 25) RETURNING id", Integer.class, gimnasio);
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago, estado) "
                + "VALUES (?, ?, 25, 'Efectivo', 'Confirmado') RETURNING id", UUID.class, gimnasio, socio);
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?, ?, 'Activa')", gimnasio, socio, tipo, pago, HOY, HOY.plusDays(20));
    }

    private JsonNode resumen() throws Exception {
        return json(pedir(get("/api/plataforma/resumen"), plataforma.token()).andExpect(status().isOk()));
    }

    private static long sube(JsonNode antes, JsonNode despues, String campo) {
        return despues.get(campo).asLong() - antes.get(campo).asLong();
    }

    private static BigDecimal ingreso(JsonNode resumen, String moneda) {
        for (JsonNode fila : resumen.get("ingresoMensualEsperado")) {
            if (moneda.equals(fila.get("moneda").asString())) {
                return monto(fila, "total");
            }
        }
        return BigDecimal.ZERO;
    }

    private static BigDecimal monto(JsonNode nodo, String campo) {
        return new BigDecimal(nodo.get(campo).toString());
    }

    private static long cantidad(JsonNode meses, String mes) {
        for (JsonNode fila : meses) {
            if (mes.equals(fila.get("mes").asString())) {
                return fila.get("cantidad").asLong();
            }
        }
        throw new AssertionError("Falta el mes " + mes);
    }

    /** Del más nuevo al más viejo; tipo null = todos. */
    private List<JsonNode> eventos(UUID gimnasio, String tipo) throws Exception {
        List<JsonNode> eventos = new ArrayList<>();
        for (JsonNode evento : detalle(gimnasio).get("historial")) {
            if (tipo == null || tipo.equals(evento.get("tipo").asString())) {
                eventos.add(evento);
            }
        }
        return eventos;
    }

    private List<String> tipos(UUID gimnasio) throws Exception {
        return eventos(gimnasio, null).stream().map(evento -> evento.get("tipo").asString()).toList();
    }
}
