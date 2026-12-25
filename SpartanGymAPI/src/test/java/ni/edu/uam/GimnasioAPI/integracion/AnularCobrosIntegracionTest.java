package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Un cobro mal hecho se anula con su motivo: el dinero deja de contar y todo vuelve a como estaba. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class AnularCobrosIntegracionTest extends GimnasioDePruebaBase {

    // ─── Membresías ────────────────────────────────────────────────────────

    @Test
    void elCobroGuardaQuienLoHizoYElSocioNoVeEseDato() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);

        assertThat(leer("/api/operacion/pagos", admin).get(0).get("cobradoPor").asString()).isEqualTo(recepcion.correo());
        assertThat(leer("/api/operacion/pagos/socio/" + socio, cuentaSocio).get(0).get("cobradoPor").isNull()).isTrue();
        assertThat(leer("/api/finanzas", admin).get(0).get("usuario").asString()).isEqualTo(recepcion.correo());
    }

    @Test
    void anularElPrimerCobroDejaAlSocioSinMembresiaYSinIngreso() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);

        anular("/api/pagos/" + pago, "Era otro socio", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("Anulado"))
                .andExpect(jsonPath("$.anuladoPor").value(admin.correo()))
                .andExpect(jsonPath("$.anuladoMotivo").value("Era otro socio"));

        assertThat(membresiaDe(pago)).isEqualTo("Cancelada");
        assertThat(jdbc.queryForObject("SELECT estado_acceso FROM socios WHERE usuario_id = ?", String.class, socio)).isEqualTo("Inactivo");
        assertThat(leer("/api/finanzas", admin)).isEmpty();
        assertThat(decimal(leer("/api/reportes/resumen", admin).get("ingresosTotales"))).isZero();
    }

    @Test
    void anularUnaRenovacionDevuelveLaMembresiaAnteriorConSuFecha() throws Exception {
        String primero = cobrar(socio, mensual, "Efectivo", recepcion);
        LocalDate vencia = venceLa(primero);
        String segundo = cobrar(socio, mensual, "Efectivo", recepcion);
        assertThat(membresiaDe(primero)).isEqualTo("Renovada");

        // Primero el más reciente: si no, la fecha de la otra quedaría sobre algo que ya no existe.
        assertThat(json(anular("/api/pagos/" + primero, "Mal cobrado", admin).andExpect(status().isConflict())).get("detail").asString())
                .contains("más reciente");
        anular("/api/pagos/" + segundo, "Se cobró dos veces", admin).andExpect(status().isOk());

        assertThat(membresiaDe(primero)).isEqualTo("Activa");
        assertThat(venceLa(primero)).isEqualTo(vencia);
        assertThat(membresiaDe(segundo)).isEqualTo("Cancelada");
        // Y ahora sí se puede con el primero.
        anular("/api/pagos/" + primero, "También", admin).andExpect(status().isOk());
    }

    @Test
    void siLaAnteriorYaPasoQuedaVencida() throws Exception {
        String primero = cobrar(socio, mensual, "Efectivo", recepcion);
        String segundo = cobrar(socio, mensual, "Efectivo", recepcion);
        jdbc.update("UPDATE membresias_socio SET fecha_vencimiento = ? WHERE pago_id = ?::uuid", FechaNegocio.hoy().minusDays(1), primero);

        anular("/api/pagos/" + segundo, "Mal cobrado", admin).andExpect(status().isOk());

        assertThat(membresiaDe(primero)).isEqualTo("Vencida");
    }

    @Test
    void anularUnPlanProgramadoVuelveADejarloPedido() throws Exception {
        int trimestral = plan(gimnasio, "Trimestral", 90, 2400);
        String actual = cobrar(socio, mensual, "Efectivo", recepcion);
        jdbc.update("UPDATE socios SET tipo_membresia_siguiente_id = ? WHERE usuario_id = ?", trimestral, socio);
        String programado = cobrar(socio, trimestral, "Efectivo", recepcion);
        assertThat(membresiaDe(programado)).isEqualTo("Programada");

        anular("/api/pagos/" + programado, "Se arrepintió", admin).andExpect(status().isOk());

        assertThat(membresiaDe(actual)).isEqualTo("Activa");
        assertThat(jdbc.queryForObject("SELECT tipo_membresia_siguiente_id FROM socios WHERE usuario_id = ?", Integer.class, socio))
                .isEqualTo(trimestral);
    }

    @Test
    void anularNoLevantaUnaSuspension() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        String segundo = cobrar(socio, mensual, "Efectivo", recepcion);
        jdbc.update("UPDATE socios SET estado_acceso = 'Suspendido' WHERE usuario_id = ?", socio);

        anular("/api/pagos/" + segundo, "Mal cobrado", admin).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT estado_acceso FROM socios WHERE usuario_id = ?", String.class, socio)).isEqualTo("Suspendido");
    }

    @Test
    void soloAdministracionAnulaYSiempreConMotivo() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);

        anular("/api/pagos/" + pago, "Porque sí", recepcion).andExpect(status().isForbidden());
        anular("/api/pagos/" + pago, " a ", admin).andExpect(status().isBadRequest());
        assertThat(membresiaDe(pago)).isEqualTo("Activa");
    }

    @Test
    void anularDosVecesNoCambiaNadaMas() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);
        anular("/api/pagos/" + pago, "Mal cobrado", admin).andExpect(status().isOk());

        anular("/api/pagos/" + pago, "Otra vez", admin).andExpect(status().isConflict());
        assertThat(leer("/api/operacion/pagos", admin).get(0).get("anuladoMotivo").asString()).isEqualTo("Mal cobrado");
    }

    // ─── Ventas ────────────────────────────────────────────────────────────

    @Test
    void anularUnaVentaDevuelveElStockUnaSolaVezYQuitaElIngreso() throws Exception {
        String venta = vender(agua, 2, "Efectivo", recepcion);
        assertThat(stock(agua)).isEqualTo(3);
        assertThat(leer("/api/finanzas", admin)).hasSize(1);

        CompletableFuture<Integer> uno = CompletableFuture.supplyAsync(() -> estadoAlAnular(venta));
        CompletableFuture<Integer> otro = CompletableFuture.supplyAsync(() -> estadoAlAnular(venta));
        assertThat(java.util.List.of(uno.get(), otro.get())).containsExactlyInAnyOrder(200, 409);

        assertThat(stock(agua)).isEqualTo(5);
        assertThat(leer("/api/finanzas", admin)).isEmpty();
        assertThat(decimal(leer("/api/reportes/resumen", admin).get("ingresosTotales"))).isZero();
        JsonNode guardada = leer("/api/ventas/productos/" + venta, admin);
        assertThat(guardada.get("estado").asString()).isEqualTo("Anulada");
        assertThat(guardada.get("anuladaPor").asString()).isEqualTo(admin.correo());
        assertThat(guardada.get("anuladaMotivo").asString()).isEqualTo("Error de caja");
        assertThat(guardada.get("stockDevuelto").asBoolean()).isTrue();
    }

    @Test
    void unPreparadoDevuelveSusInsumosAunqueLaRecetaCambie() throws Exception {
        UUID leche = producto(gimnasio, centro, "Leche", 10, 10);
        UUID batido = producto(gimnasio, centro, "Batido", 60, 0);
        jdbc.update("INSERT INTO producto_componentes (gimnasio_id, producto_id, insumo_id, cantidad) VALUES (?, ?, ?, 2)", gimnasio, batido, leche);
        String venta = vender(batido, 3, "Efectivo", recepcion);
        assertThat(stock(leche)).isEqualTo(4);
        jdbc.update("UPDATE producto_componentes SET cantidad = 5 WHERE producto_id = ?", batido);

        anular("/api/ventas/productos/" + venta, "Error de caja", admin).andExpect(status().isOk());

        assertThat(stock(leche)).isEqualTo(10);
    }

    @Test
    void unaVentaAnteriorSinDetalleDeStockSeAnulaYLoAvisa() throws Exception {
        String venta = vender(agua, 2, "Efectivo", recepcion);
        jdbc.update("DELETE FROM reservas_ventas_productos WHERE venta_id = ?::uuid", venta);

        anular("/api/ventas/productos/" + venta, "Error de caja", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.stockDevuelto").value(false));
        assertThat(stock(agua)).isEqualTo(3);
    }

    @Test
    void unPedidoSinPagarSeCancelaNoSeAnula() throws Exception {
        String codigo = json(mandar("/api/ventas/productos/pedido",
                "{\"metodoPago\":\"Efectivo\",\"detalles\":[{\"productoId\":\"%s\",\"cantidad\":1}]}".formatted(agua), cuentaSocio))
                .get("id").asString();

        anular("/api/ventas/productos/" + codigo, "Error de caja", admin).andExpect(status().isConflict());
        assertThat(stock(agua)).isEqualTo(4);
    }

    @Test
    void recepcionNoAnulaVentas() throws Exception {
        String venta = vender(agua, 1, "Efectivo", recepcion);
        anular("/api/ventas/productos/" + venta, "Error de caja", recepcion).andExpect(status().isForbidden());
    }

    // ─── Movimientos anotados a mano (#126) ────────────────────────────────

    @Test
    void laMembresiaAnotadaAManoSeAvisaYAlAnularlaElTotalEsElCorrecto() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        // Como se anotaba antes: a mano, sin sucursal y además cobrada en Renovaciones.
        UUID aMano = jdbc.queryForObject("INSERT INTO movimientos_financieros (gimnasio_id, concepto, monto, tipo, metodo, categoria, usuario) "
                + "VALUES (?, 'Mensualidad de Ana', 900, 'ingreso', 'Efectivo', 'Membresía', 'x') RETURNING id", UUID.class, gimnasio);

        JsonNode avisos = leer("/api/finanzas/avisos", admin);
        assertThat(avisos.get("membresiasAMano")).hasSize(1);
        assertThat(avisos.get("membresiasAMano").get(0).get("id").asString()).isEqualTo(aMano.toString());
        assertThat(avisos.get("sinSucursal").asInt()).isEqualTo(1);
        // Nada se cambia solo.
        assertThat(decimal(leer("/api/reportes/resumen", admin).get("ingresosTotales"))).isEqualByComparingTo("1800");

        anular("/api/finanzas/" + aMano, "Ya estaba cobrada", admin).andExpect(status().isOk());

        assertThat(decimal(leer("/api/reportes/resumen", admin).get("ingresosTotales"))).isEqualByComparingTo("900");
        assertThat(leer("/api/finanzas/avisos", admin).get("membresiasAMano")).isEmpty();
        assertThat(leer("/api/finanzas", admin)).hasSize(1);
    }

    @Test
    void unaMembresiaYaNoSeAnotaAManoYUnMovimientoDeVentaSeAnulaDesdeLaVenta() throws Exception {
        mandar("/api/finanzas", "{\"concepto\":\"Ana\",\"monto\":900,\"tipo\":\"ingreso\",\"metodo\":\"Efectivo\",\"categoria\":\"membresia\"}", admin)
                .andExpect(status().isBadRequest());

        vender(agua, 1, "Efectivo", recepcion);
        String movimiento = leer("/api/finanzas", admin).get(0).get("id").asString();
        anular("/api/finanzas/" + movimiento, "Error de caja", admin).andExpect(status().isConflict());
    }

    @Test
    void conUnaSolaSucursalElMovimientoQuedaEnElla() throws Exception {
        UUID otro = crearGimnasio();
        Cuenta suAdmin = crearCuenta(otro, "ROLE_ADMIN");
        UUID unica = sucursal(otro, "Única");
        mandar("/api/finanzas", "{\"concepto\":\"Luz\",\"monto\":50,\"tipo\":\"gasto\",\"metodo\":\"Efectivo\",\"categoria\":\"Servicios\"}", suAdmin)
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT sucursal_id FROM movimientos_financieros WHERE gimnasio_id = ?", UUID.class, otro)).isEqualTo(unica);
    }

    @Test
    void elPagoSeQuedaEnLaSucursalDondeSeCobroAunqueElSocioCambie() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        jdbc.update("UPDATE socios SET sucursal_id = ? WHERE usuario_id = ?", norte, socio);

        assertThat(ingresosDe(centro)).isEqualByComparingTo("900");
        assertThat(ingresosDe(norte)).isZero();
    }

    // ─── Otro gimnasio ─────────────────────────────────────────────────────

    @Test
    void otroGimnasioNoAnulaNadaDeEste() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);
        String venta = vender(agua, 1, "Efectivo", recepcion);
        Cuenta ajeno = crearCuenta(crearGimnasio(), "ROLE_ADMIN");

        anular("/api/pagos/" + pago, "No es mío", ajeno).andExpect(status().isNotFound());
        anular("/api/ventas/productos/" + venta, "No es mía", ajeno).andExpect(status().isNotFound());
        assertThat(membresiaDe(pago)).isEqualTo("Activa");
        assertThat(stock(agua)).isEqualTo(4);
        assertThat(leer("/api/finanzas/avisos", ajeno).get("sinSucursal").asInt()).isZero();
    }

    private int estadoAlAnular(String venta) {
        try {
            return anular("/api/ventas/productos/" + venta, "Error de caja", admin).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private BigDecimal ingresosDe(UUID sucursal) throws Exception {
        return decimal(json(pedir(get("/api/reportes/resumen").header("X-Sucursal-Id", sucursal), admin.token())).get("ingresosTotales"));
    }
}
