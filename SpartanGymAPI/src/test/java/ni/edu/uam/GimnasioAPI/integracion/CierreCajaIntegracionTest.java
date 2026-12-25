package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cerrar la caja (#112): cada cobro entra en un solo cierre y lo contado se compara con lo esperado. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class CierreCajaIntegracionTest extends GimnasioDePruebaBase {

    @Test
    void recepcionVeLoCobradoPorMetodoYQuedaLaDiferencia() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        vender(agua, 2, "Tarjeta", recepcion);
        vender(agua, 1, "Efectivo", recepcion);
        mandar("/api/finanzas", """
                {"concepto":"Limpieza","monto":120,"tipo":"gasto","metodo":"Efectivo","categoria":"Servicios","sucursalId":"%s"}""".formatted(centro), admin)
                .andExpect(status().isOk());

        JsonNode abierta = leer("/api/caja?sucursalId=" + centro, recepcion);
        assertThat(decimal(abierta.get("efectivo"))).isEqualByComparingTo("800"); // 900 + 20 - 120
        assertThat(linea(abierta, "Efectivo").get("ingresos").decimalValue()).isEqualByComparingTo("920");
        assertThat(linea(abierta, "Efectivo").get("gastos").decimalValue()).isEqualByComparingTo("120");
        assertThat(linea(abierta, "Tarjeta").get("ingresos").decimalValue()).isEqualByComparingTo("40");

        String id = json(cerrar(centro, "100", "890", "Faltó un billete", recepcion).andExpect(status().isOk())
                .andExpect(jsonPath("$.esperado").value(900.0))
                .andExpect(jsonPath("$.diferencia").value(-10.0))
                .andExpect(jsonPath("$.cerradoPor").value(recepcion.correo()))).get("id").asString();

        // Se vuelve a consultar igual aunque después se siga cobrando.
        vender(agua, 1, "Efectivo", recepcion);
        JsonNode guardado = leer("/api/caja/cierres/" + id, recepcion);
        assertThat(decimal(guardado.get("esperado"))).isEqualByComparingTo("900");
        assertThat(linea(guardado, "Tarjeta").get("ingresos").decimalValue()).isEqualByComparingTo("40");
        assertThat(guardado.get("nota").asString()).isEqualTo("Faltó un billete");
        assertThat(leer("/api/caja/cierres?sucursalId=" + centro, admin)).hasSize(1);
        // Lo cobrado después va en el siguiente.
        assertThat(decimal(leer("/api/caja?sucursalId=" + centro, recepcion).get("efectivo"))).isEqualByComparingTo("20");
    }

    @Test
    void anularAlgoYaCerradoSaleDeLaCajaDeHoyYNoCambiaElCierre() throws Exception {
        String venta = vender(agua, 1, "Efectivo", recepcion);
        String id = json(cerrar(centro, "0", "20", "", recepcion)).get("id").asString();
        anular("/api/ventas/productos/" + venta, "Lo devolvió", admin).andExpect(status().isOk());

        assertThat(linea(leer("/api/caja?sucursalId=" + centro, recepcion), "Efectivo").get("devuelto").decimalValue()).isEqualByComparingTo("20");
        assertThat(decimal(leer("/api/caja?sucursalId=" + centro, recepcion).get("efectivo"))).isEqualByComparingTo("-20");
        assertThat(decimal(leer("/api/caja/cierres/" + id, recepcion).get("esperado"))).isEqualByComparingTo("20");

        // Algo cobrado y anulado antes de cerrar no cuenta para nada.
        anular("/api/ventas/productos/" + vender(agua, 1, "Efectivo", recepcion), "Error de caja", admin);
        assertThat(decimal(leer("/api/caja?sucursalId=" + centro, recepcion).get("efectivo"))).isEqualByComparingTo("-20");
    }

    @Test
    void dosCierresALaVezNoCuentanLoMismoDosVeces() throws Exception {
        vender(agua, 1, "Efectivo", recepcion);
        CompletableFuture<Integer> uno = CompletableFuture.supplyAsync(() -> estadoAlCerrar());
        CompletableFuture<Integer> otro = CompletableFuture.supplyAsync(() -> estadoAlCerrar());

        // El segundo ya no tiene nada que cerrar.
        assertThat(List.of(uno.get(), otro.get())).containsExactlyInAnyOrder(200, 409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cierres_caja WHERE sucursal_id = ?", Integer.class, centro)).isEqualTo(1);
    }

    @Test
    void unDescuadreNecesitaExplicacion() throws Exception {
        vender(agua, 1, "Efectivo", recepcion);
        cerrar(centro, "0", "15", "", recepcion).andExpect(status().isBadRequest());
        cerrar(centro, "0", "-1", "x", recepcion).andExpect(status().isBadRequest());
        cerrar(centro, "0", "20", "", recepcion).andExpect(status().isOk());
    }

    @Test
    void cadaQuienConSuSucursalYSuGimnasio() throws Exception {
        vender(agua, 1, "Efectivo", recepcion);
        String id = json(cerrar(centro, "0", "20", "", recepcion)).get("id").asString();
        Cuenta deNorte = recepcionista(gimnasio, norte);
        UUID otro = crearGimnasio();
        Cuenta ajeno = crearCuenta(otro, "ROLE_ADMIN");

        pedir(get("/api/caja?sucursalId=" + centro), deNorte.token()).andExpect(status().isForbidden());
        pedir(get("/api/caja/cierres/" + id), deNorte.token()).andExpect(status().isForbidden());
        // Sin decir cuál, recepción ve la suya.
        assertThat(leer("/api/caja", deNorte).get("sucursalId").asString()).isEqualTo(norte.toString());
        assertThat(leer("/api/caja/cierres", deNorte)).isEmpty();

        pedir(get("/api/caja?sucursalId=" + centro), ajeno.token()).andExpect(status().isNotFound());
        pedir(get("/api/caja/cierres/" + id), ajeno.token()).andExpect(status().isNotFound());
        assertThat(leer("/api/caja/cierres", ajeno)).isEmpty();
        pedir(get("/api/caja"), cuentaSocio.token()).andExpect(status().isForbidden());
    }

    @Test
    void unMovimientoYaCerradoNoSePierdeSiSeConsultaAntesDelPrimerCierre() throws Exception {
        // Lo de antes de usar cierres no se le carga a nadie.
        jdbc.update("INSERT INTO movimientos_financieros (gimnasio_id, concepto, monto, tipo, metodo, categoria, usuario, sucursal_id, fecha_transaccion) "
                + "VALUES (?, 'Viejo', 500, 'ingreso', 'Efectivo', 'Suplemento', 'x', ?, now() - interval '40 days')", gimnasio, centro);
        assertThat(decimal(leer("/api/caja?sucursalId=" + centro, recepcion).get("efectivo"))).isZero();
    }

    private ResultActions cerrar(UUID sucursal, String fondo, String contado, String nota, Cuenta quien) throws Exception {
        return mandar("/api/caja/cierres", "{\"sucursalId\":\"%s\",\"fondo\":%s,\"contado\":%s,\"nota\":\"%s\"}"
                .formatted(sucursal, fondo, contado, nota), quien);
    }

    private int estadoAlCerrar() {
        try {
            return cerrar(centro, "0", "20", "", recepcion).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static JsonNode linea(JsonNode caja, String metodo) {
        for (JsonNode linea : caja.get("metodos")) {
            if (metodo.equals(linea.get("metodo").asString())) return linea;
        }
        throw new AssertionError("Sin línea de " + metodo + " en " + caja);
    }
}
