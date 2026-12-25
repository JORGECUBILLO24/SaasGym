package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Numeración seguida, sin huecos ni repetidos, y apagada hasta que el contador revise los datos. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class FacturaFiscalIntegracionTest extends GimnasioDePruebaBase {

    @Test
    void sinLaRevisionDelContadorNoSeFactura() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);
        emitir("pagoId", pago, recepcion).andExpect(status().isConflict());
        datos(false, admin).andExpect(status().isOk());
        serie(centro, 1, 100, admin).andExpect(status().isOk());
        emitir("pagoId", pago, recepcion).andExpect(status().isConflict());
        assertThat(leer("/api/fiscal/cobro?pagoId=" + pago, recepcion).get("sePuede").asBoolean()).isFalse();
        assertThat(leer("/api/fiscal/activa", recepcion).get("activa").asBoolean()).isFalse();
        // Sin impuesto guardado se cobraría con 0 % sin que nadie lo notara.
        datos(true, admin).andExpect(status().isBadRequest());
        impuesto();
        datos(true, admin).andExpect(status().isOk());
        assertThat(leer("/api/fiscal/activa", recepcion).get("activa").asBoolean()).isTrue();
        emitir("pagoId", pago, recepcion).andExpect(status().isOk()).andExpect(jsonPath("$.numero").value(1));
        // Cambiar un dato pide revisarlo otra vez.
        datos(false, admin);
        emitir("pagoId", cobrar(socio, mensual, "Efectivo", recepcion), recepcion).andExpect(status().isConflict());
    }

    @Test
    void laFacturaSeparaElImpuestoYNoCambiaAunqueCambienLosDatos() throws Exception {
        activar();
        JsonNode f = json(emitir("pagoId", cobrar(socio, mensual, "Efectivo", recepcion), recepcion).andExpect(status().isOk()));
        assertThat(decimal(f.get("total"))).isEqualByComparingTo("900");
        assertThat(decimal(f.get("subtotal"))).isEqualByComparingTo("782.61");
        assertThat(decimal(f.get("impuesto"))).isEqualByComparingTo("117.39");
        assertThat(f.get("lineas").get(0).get("descripcion").asString()).isEqualTo("Membresía Mensual");
        assertThat(f.get("cliente").asString()).isEqualTo("Ana Prueba");

        pedir(put("/api/fiscal/datos").content("{\"razonSocial\":\"Otra\",\"identificacion\":\"J2\",\"direccion\":\"X\",\"nombreImpuesto\":\"IVA\"}"), admin.token())
                .andExpect(status().isOk());
        assertThat(leer("/api/fiscal/facturas/" + f.get("id").asString(), recepcion).get("emisor").get("razonSocial").asString()).isEqualTo("Gimnasio de Prueba, S.A.");

        activar();
        JsonNode venta = json(emitir("ventaId", vender(agua, 2, "Tarjeta", recepcion), recepcion).andExpect(status().isOk()));
        assertThat(venta.get("lineas").get(0).get("cantidad").asInt()).isEqualTo(2);
        assertThat(decimal(venta.get("subtotal")).add(decimal(venta.get("impuesto")))).isEqualByComparingTo(decimal(venta.get("total")));
    }

    @Test
    void variasALaVezSalenSeguidasYPedirlaDosVecesDaLaMisma() throws Exception {
        activar();
        List<String> ventas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            ventas.add(vender(agua, 1, "Efectivo", recepcion));
        }
        ventas.add(ventas.get(0));
        ventas.add(ventas.get(0));
        List<CompletableFuture<Integer>> pedidas = ventas.stream().map(v -> CompletableFuture.supplyAsync(() -> {
            try {
                return json(emitir("ventaId", v, recepcion).andExpect(status().isOk())).get("numero").asInt();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toList();
        assertThat(pedidas.stream().map(CompletableFuture::join).distinct().sorted().toList()).containsExactly(1, 2, 3, 4);
    }

    @Test
    void anularElCobroAnulaLaFacturaYSuNumeroNoVuelve() throws Exception {
        activar();
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);
        String id = json(emitir("pagoId", pago, recepcion)).get("id").asString();
        anular("/api/pagos/" + pago, "Se equivocó de socio", admin).andExpect(status().isOk());
        JsonNode f = leer("/api/fiscal/facturas/" + id, recepcion);
        assertThat(f.get("anuladaMotivo").asString()).isEqualTo("Se equivocó de socio");
        emitir("pagoId", pago, recepcion).andExpect(status().isConflict());

        // Un dato mal escrito: se anula solo la factura y se emite otra.
        String venta = vender(agua, 1, "Efectivo", recepcion);
        String mala = json(emitir("ventaId", venta, recepcion)).get("id").asString();
        anular("/api/fiscal/facturas/" + mala, "RUC equivocado", recepcion).andExpect(status().isForbidden());
        anular("/api/fiscal/facturas/" + mala, "RUC equivocado", admin).andExpect(status().isOk());
        anular("/api/fiscal/facturas/" + mala, "RUC equivocado", admin).andExpect(status().isConflict());
        emitir("ventaId", venta, recepcion).andExpect(status().isOk()).andExpect(jsonPath("$.numero").value(3));
        anular("/api/ventas/productos/" + venta, "Lo devolvió", admin).andExpect(status().isOk());
        assertThat(leer("/api/fiscal/facturas?desde=" + LocalDate.now().minusDays(2) + "&hasta=" + LocalDate.now().plusDays(1), admin)
                .valueStream().allMatch(x -> !x.get("anuladaEn").isNull())).isTrue();
    }

    @Test
    void noSePasaDelRangoNiSeReutilizanNumeros() throws Exception {
        impuesto();
        datos(true, admin);
        serie(centro, 5, 5, admin).andExpect(status().isOk());
        emitir("ventaId", vender(agua, 1, "Efectivo", recepcion), recepcion).andExpect(jsonPath("$.numero").value(5));
        emitir("ventaId", vender(agua, 1, "Efectivo", recepcion), recepcion).andExpect(status().isConflict());
        serie(centro, 1, 50, admin).andExpect(status().isConflict());
        serie(norte, 5, 9, admin).andExpect(status().isConflict());
        serie(norte, 6, 9, admin).andExpect(status().isOk());
        serie(centro, 9, 2, admin).andExpect(status().isBadRequest());
        jdbc.update("UPDATE series_fiscales SET hasta = 90, vence = DATE '2020-01-01' WHERE sucursal_id = ?", centro);
        emitir("ventaId", vender(agua, 1, "Efectivo", recepcion), recepcion).andExpect(status().isConflict());
    }

    @Test
    void cadaQuienConSuSucursalYSuGimnasio() throws Exception {
        activar();
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);
        String id = json(emitir("pagoId", pago, recepcion)).get("id").asString();
        Cuenta deNorte = recepcionista(gimnasio, norte);
        pedir(get("/api/fiscal/facturas/" + id), deNorte.token()).andExpect(status().isForbidden());
        emitir("pagoId", pago, deNorte).andExpect(status().isForbidden());

        UUID otro = crearGimnasio();
        Cuenta ajeno = crearCuenta(otro, "ROLE_ADMIN");
        pedir(get("/api/fiscal/facturas/" + id), ajeno.token()).andExpect(status().isNotFound());
        pedir(get("/api/fiscal/cobro?pagoId=" + pago), ajeno.token()).andExpect(status().isNotFound());
        emitir("pagoId", pago, ajeno).andExpect(status().isNotFound());
        serie(centro, 1, 9, ajeno).andExpect(status().isNotFound());
        assertThat(leer("/api/fiscal/datos", ajeno).get("datos").isNull()).isTrue();
        assertThat(leer("/api/fiscal/facturas?desde=2020-01-01&hasta=2020-12-31", ajeno)).isEmpty();
        pedir(get("/api/fiscal/datos"), recepcion.token()).andExpect(status().isForbidden());
        pedir(get("/api/fiscal/facturas/" + id), cuentaSocio.token()).andExpect(status().isForbidden());
    }

    private void impuesto() throws Exception {
        pedir(put("/api/configuracion").content("{\"taxRate\":15,\"currency\":\"NIO\"}"), admin.token()).andExpect(status().isOk());
    }

    private void activar() throws Exception {
        impuesto();
        datos(true, admin).andExpect(status().isOk());
        if (leer("/api/fiscal/datos", admin).get("series").valueStream().allMatch(s -> s.get("hasta").isNull())) {
            serie(centro, 1, 100, admin).andExpect(status().isOk());
        }
    }

    private ResultActions datos(boolean revisado, Cuenta quien) throws Exception {
        return pedir(put("/api/fiscal/datos").content("""
                {"razonSocial":"Gimnasio de Prueba, S.A.","identificacion":"J0000000000000","direccion":"Managua","nombreImpuesto":"IVA",
                 "contador":"Contador de Prueba","revisado":%s}""".formatted(revisado)), quien.token());
    }

    private ResultActions serie(UUID sucursal, int desde, int hasta, Cuenta quien) throws Exception {
        return pedir(put("/api/fiscal/series/" + sucursal).content("{\"serie\":\"A\",\"autorizacion\":\"AUT-1\",\"desde\":%d,\"hasta\":%d}".formatted(desde, hasta)), quien.token());
    }

    private ResultActions emitir(String de, String id, Cuenta quien) throws Exception {
        return mandar("/api/fiscal/facturas", "{\"" + de + "\":\"" + id + "\"}", quien);
    }
}
