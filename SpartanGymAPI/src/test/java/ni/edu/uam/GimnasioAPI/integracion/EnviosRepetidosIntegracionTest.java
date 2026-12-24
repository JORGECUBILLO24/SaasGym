package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.services.EnviosUnicos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Un envío que se repite con la misma Idempotency-Key no crea nada dos veces: ni cuando la respuesta
 * se perdió y se reintenta, ni cuando llegan dos a la vez.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class EnviosRepetidosIntegracionTest extends SuscripcionesPostgresBase {

    @Autowired EnviosUnicos enviosUnicos;
    @Autowired @Qualifier("corsConfigurationSource") CorsConfigurationSource corsConfigurationSource;

    UUID gimnasio;
    UUID sucursal;
    UUID socio;
    UUID producto;
    UUID cuentaBancaria;
    int plan;
    Cuenta admin;
    Cuenta cuentaSocio;

    @BeforeEach
    void prepararGimnasio() {
        gimnasio = crearGimnasio();
        admin = crearCuenta(gimnasio, "ROLE_ADMIN");
        sucursal = jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, 'Centro', 'Managua', 50, '06:00', '21:00') RETURNING id", UUID.class, gimnasio);
        cuentaSocio = crearCuenta(gimnasio, "ROLE_SOCIO");
        socio = cuentaSocio.id();
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Ana', 'Prueba', ?)",
                socio, gimnasio, sucursal);
        plan = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, 'Mensual', 30, 900) RETURNING id", Integer.class, gimnasio);
        producto = UUID.randomUUID();
        jdbc.update("INSERT INTO productos_inventario (id, gimnasio_id, nombre, categoria, precio, stock, sucursal_id) "
                + "VALUES (?, ?, 'Agua', 'Bebidas', 20, 5, ?)", producto, gimnasio, sucursal);
        cuentaBancaria = jdbc.queryForObject("INSERT INTO cuentas_bancarias (gimnasio_id, banco, tipo_cuenta, numero_cuenta, titular, moneda) "
                + "VALUES (?, 'Banco', 'Ahorro', '123456', 'Gimnasio', 'NIO') RETURNING id", UUID.class, gimnasio);
    }

    // ─── Respuesta perdida y reintento ─────────────────────────────────────

    @Test
    void laRespuestaRepetidaVaMarcadaYElPanelPuedeLeerLaMarca() throws Exception {
        String cuerpo = "{\"idSocio\":\"%s\",\"idTipoMembresia\":%d,\"metodoPago\":\"Efectivo\"}".formatted(socio, plan);

        MvcResult primera = mandar("/api/pagos/renovar", cuerpo, "cobro-marca-1", admin);
        MvcResult reintento = mandar("/api/pagos/renovar", cuerpo, "cobro-marca-1", admin);

        assertThat(primera.getResponse().getHeader("Idempotency-Replayed")).isNull();
        assertThat(reintento.getResponse().getHeader("Idempotency-Replayed")).isEqualTo("true");
        // La web está en otro dominio: sin exponerla, el navegador se la esconde.
        CorsConfiguration cors = corsConfigurationSource.getCorsConfiguration(
                new MockHttpServletRequest("POST", "/api/pagos/renovar"));
        assertThat(cors.getExposedHeaders()).contains("Idempotency-Replayed");
    }

    @Test
    void reintentarUnaRutinaNoLaAsignaDosVeces() throws Exception {
        UUID entrenador = crearCuenta(gimnasio, "ROLE_ENTRENADOR").id();
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Luis', 'Prueba', ?)",
                entrenador, gimnasio, sucursal);
        Long ejercicio = jdbc.queryForObject("SELECT MIN(id) FROM ejercicios", Long.class);
        String cuerpo = """
                {"idSocio":"%s","idEntrenador":"%s","nombre":"Fuerza","detalles":[{"idEjercicio":%d,"series":3,"repeticiones":10}]}
                """.formatted(socio, entrenador, ejercicio);

        String primera = enviar("/api/rutinas", cuerpo, "rutina-0001", admin);
        String reintento = enviar("/api/rutinas", cuerpo, "rutina-0001", admin);

        assertThat(reintento).isEqualTo(primera);
        assertThat(filas("rutinas")).isEqualTo(1);
    }

    @Test
    void reintentarUnCobroDeMembresiaNoCobraDosVeces() throws Exception {
        String cuerpo = "{\"idSocio\":\"%s\",\"idTipoMembresia\":%d,\"metodoPago\":\"Efectivo\"}".formatted(socio, plan);

        String primera = enviar("/api/pagos/renovar", cuerpo, "cobro-0001", admin);
        String reintento = enviar("/api/pagos/renovar", cuerpo, "cobro-0001", admin);

        assertThat(reintento).isEqualTo(primera);
        assertThat(leer(primera).get("numeroFactura").asString()).isNotBlank();
        assertThat(filas("pagos")).isEqualTo(1);
        assertThat(filas("membresias_socio")).isEqualTo(1);
    }

    @Test
    void reintentarUnaVentaNoVendeNiDescuentaDosVeces() throws Exception {
        String primera = enviar("/api/ventas/productos", venta(2), "venta-0001", admin);
        String reintento = enviar("/api/ventas/productos", venta(2), "venta-0001", admin);

        assertThat(reintento).isEqualTo(primera);
        assertThat(filas("ventas_productos")).isEqualTo(1);
        assertThat(filas("movimientos_financieros")).isEqualTo(1);
        assertThat(stock()).isEqualTo(3);
    }

    @Test
    void reintentarUnPedidoDeLaAppNoApartaDosVecesYSuCobroTampocoEntraDosVeces() throws Exception {
        String cuerpo = "{\"metodoPago\":\"Efectivo\",\"detalles\":[{\"productoId\":\"%s\",\"cantidad\":1}]}".formatted(producto);

        String primera = enviar("/api/ventas/productos/pedido", cuerpo, "pedido-0001", cuentaSocio);
        String reintento = enviar("/api/ventas/productos/pedido", cuerpo, "pedido-0001", cuentaSocio);

        assertThat(reintento).isEqualTo(primera);
        assertThat(filas("ventas_productos")).isEqualTo(1);
        assertThat(stock()).isEqualTo(4);

        String ruta = "/api/ventas/productos/pedido/" + leer(primera).get("codigoPedido").asString() + "/confirmar";
        String cobro = enviar(ruta, "{\"montoRecibido\":20}", "cobro-pedido-1", admin);

        assertThat(enviar(ruta, "{\"montoRecibido\":20}", "cobro-pedido-1", admin)).isEqualTo(cobro);
        assertThat(filas("movimientos_financieros")).isEqualTo(1);
    }

    @Test
    void reintentarUnMovimientoDeFinanzasNoLoAnotaDosVeces() throws Exception {
        String cuerpo = "{\"concepto\":\"Luz\",\"monto\":500,\"tipo\":\"gasto\",\"metodo\":\"Efectivo\",\"categoria\":\"Servicios\"}";

        String primera = enviar("/api/finanzas", cuerpo, "gasto-0001", admin);

        assertThat(enviar("/api/finanzas", cuerpo, "gasto-0001", admin)).isEqualTo(primera);
        assertThat(filas("movimientos_financieros")).isEqualTo(1);
    }

    @Test
    void reintentarUnaTransferenciaYSuAprobacionDevuelveLoMismo() throws Exception {
        String cuerpo = "{\"tipoMembresiaId\":%d,\"cuentaBancariaId\":\"%s\",\"referencia\":\"REF12345\"}"
                .formatted(plan, cuentaBancaria);

        String primera = enviar("/api/pagos/mi-membresia", cuerpo, "transfer-0001", cuentaSocio);
        assertThat(enviar("/api/pagos/mi-membresia", cuerpo, "transfer-0001", cuentaSocio)).isEqualTo(primera);

        String ruta = "/api/pagos/solicitudes/" + leer(primera).get("id").asString() + "/aprobar";
        String factura = enviar(ruta, null, "aprobar-0001", admin);

        assertThat(enviar(ruta, null, "aprobar-0001", admin)).isEqualTo(factura);
        assertThat(filas("solicitudes_pago_membresia")).isEqualTo(1);
        assertThat(filas("pagos")).isEqualTo(1);
    }

    // ─── Dos a la vez ──────────────────────────────────────────────────────

    @Test
    void dosEnviosALaVezCreanUnoSolo() throws Exception {
        CompletableFuture<MvcResult> uno;
        CompletableFuture<MvcResult> otro;
        // Con el producto bloqueado desde fuera, el primer envío no puede terminar antes de que llegue el segundo.
        try (Connection candado = jdbc.getDataSource().getConnection()) {
            candado.setAutoCommit(false);
            candado.createStatement().execute("SELECT 1 FROM productos_inventario WHERE id = '" + producto + "' FOR UPDATE");
            uno = CompletableFuture.supplyAsync(() -> mandar("/api/ventas/productos", venta(2), "venta-doble-1", admin));
            otro = CompletableFuture.supplyAsync(() -> mandar("/api/ventas/productos", venta(2), "venta-doble-1", admin));
            Thread.sleep(1500);
            candado.commit();
        }
        MvcResult primero = uno.get(30, TimeUnit.SECONDS);
        MvcResult segundo = otro.get(30, TimeUnit.SECONDS);

        assertThat(List.of(primero.getResponse().getStatus(), segundo.getResponse().getStatus())).containsExactly(200, 200);
        assertThat(texto(segundo)).isEqualTo(texto(primero));
        assertThat(filas("ventas_productos")).isEqualTo(1);
        assertThat(stock()).isEqualTo(3);
    }

    // ─── Reglas de la clave ────────────────────────────────────────────────

    @Test
    void laMismaClaveConOtrosDatosDaUnErrorClaroYNoCreaNada() throws Exception {
        enviar("/api/ventas/productos", venta(1), "venta-0002", admin);

        pedir(post("/api/ventas/productos").content(venta(3)).header("Idempotency-Key", "venta-0002"), admin.token())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ENVIO_REPETIDO_DISTINTO"))
                .andExpect(jsonPath("$.detail").value(containsString("ya se guardó")));

        // Tampoco sirve la misma clave para otra cosa.
        pedir(post("/api/finanzas").content(venta(1)).header("Idempotency-Key", "venta-0002"), admin.token())
                .andExpect(status().isConflict());
        assertThat(filas("ventas_productos")).isEqualTo(1);
    }

    @Test
    void sinClaveTodoSigueComoAntes() throws Exception {
        for (int i = 0; i < 2; i++) {
            pedir(post("/api/ventas/productos").content(venta(1)), admin.token()).andExpect(status().isOk());
        }

        assertThat(filas("ventas_productos")).isEqualTo(2);
        assertThat(filas("envios_procesados")).isZero();
    }

    @Test
    void laClaveValePorUsuarioYPorGimnasio() throws Exception {
        String cuerpo = "{\"concepto\":\"Luz\",\"monto\":500,\"tipo\":\"gasto\",\"metodo\":\"Efectivo\",\"categoria\":\"Servicios\"}";
        Cuenta otroAdmin = crearCuenta(gimnasio, "ROLE_ADMIN");
        UUID otroGimnasio = crearGimnasio();
        Cuenta ajeno = crearCuenta(otroGimnasio, "ROLE_ADMIN");

        enviar("/api/finanzas", cuerpo, "compartida-1", admin);
        enviar("/api/finanzas", cuerpo, "compartida-1", otroAdmin);
        enviar("/api/finanzas", cuerpo, "compartida-1", ajeno);

        assertThat(filas("movimientos_financieros")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM movimientos_financieros WHERE gimnasio_id = ?",
                Integer.class, otroGimnasio)).isEqualTo(1);
    }

    @Test
    void unEnvioQueFallaNoGastaLaClave() throws Exception {
        jdbc.update("UPDATE productos_inventario SET stock = 0 WHERE id = ?", producto);
        pedir(post("/api/ventas/productos").content(venta(1)).header("Idempotency-Key", "venta-0003"), admin.token())
                .andExpect(status().is4xxClientError());
        jdbc.update("UPDATE productos_inventario SET stock = 5 WHERE id = ?", producto);

        enviar("/api/ventas/productos", venta(1), "venta-0003", admin);

        assertThat(filas("ventas_productos")).isEqualTo(1);
    }

    @Test
    void unaClaveMalHechaSeRechaza() throws Exception {
        for (String clave : new String[]{"corta", "x".repeat(81), "con espacios 12"}) {
            pedir(post("/api/ventas/productos").content(venta(1)).header("Idempotency-Key", clave), admin.token())
                    .andExpect(status().isBadRequest());
        }
        assertThat(filas("ventas_productos")).isZero();
    }

    @Test
    void lasClavesViejasSeBorranYLasRecientesSeQuedan() throws Exception {
        enviar("/api/ventas/productos", venta(1), "venta-vieja-1", admin);
        enviar("/api/ventas/productos", venta(1), "venta-nueva-1", admin);
        jdbc.update("UPDATE envios_procesados SET creado = now() - interval '8 days' WHERE clave = 'venta-vieja-1'");

        enviosUnicos.borrarViejos();

        assertThat(jdbc.queryForList("SELECT clave FROM envios_procesados WHERE gimnasio_id = ?", String.class, gimnasio))
                .containsExactly("venta-nueva-1");
    }

    // ─── Apoyo ─────────────────────────────────────────────────────────────

    private String venta(int cantidad) {
        return """
                {"clienteEventual":true,"clienteNombre":"Cliente","sucursalId":"%s","metodoPago":"Efectivo","montoRecibido":200,"detalles":[{"productoId":"%s","cantidad":%d}]}
                """.formatted(sucursal, producto, cantidad);
    }

    private MvcResult mandar(String ruta, String cuerpo, String clave, Cuenta cuenta) {
        try {
            var peticion = post(ruta).header("Idempotency-Key", clave);
            return pedir(cuerpo == null ? peticion : peticion.content(cuerpo), cuenta.token()).andReturn();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String enviar(String ruta, String cuerpo, String clave, Cuenta cuenta) throws Exception {
        MvcResult resultado = mandar(ruta, cuerpo, clave, cuenta);
        assertThat(resultado.getResponse().getStatus()).as(texto(resultado)).isEqualTo(200);
        return texto(resultado);
    }

    private static String texto(MvcResult resultado) throws Exception {
        return resultado.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private JsonNode leer(String json) {
        return objectMapper.readTree(json);
    }

    /** Filas de este gimnasio. */
    private int filas(String tabla) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabla + " WHERE gimnasio_id = ?", Integer.class, gimnasio);
    }

    private int stock() {
        return jdbc.queryForObject("SELECT stock FROM productos_inventario WHERE id = ?", Integer.class, producto);
    }
}
