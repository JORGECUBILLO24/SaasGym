package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lo que se vende es lo que se puede usar: los límites y las partes del plan los exige la API. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class PlanesIntegracionTest extends SuscripcionesPostgresBase {

    private static final String TODOS = "\"TIENDA\",\"FINANZAS\",\"REPORTES\",\"RUTINAS\",\"PAGINA\",\"COMIDAS_IA\"";

    private UUID gimnasio;
    private Cuenta admin;

    @BeforeEach
    void preparar() {
        gimnasio = crearGimnasio();
        admin = crearCuenta(gimnasio, "ROLE_ADMIN");
    }

    @Test
    void sinPlanNoHayLimitesYTieneTodo() throws Exception {
        for (int i = 0; i < 4; i++) {
            crearSucursal().andExpect(status().isOk());
        }
        JsonNode plan = miPlan().get("plan");
        assertThat(plan.get("id").isNull()).isTrue();
        assertThat(plan.get("sucursales").get("usados").asInt()).isEqualTo(4);
        assertThat(plan.get("sucursales").get("maximo").isNull()).isTrue();
        assertThat(plan.get("modulos").size()).isEqualTo(6);
    }

    @Test
    void noDejaPasarseDeSucursalesHastaQueSeLeDanMas() throws Exception {
        UUID plan = crearPlan("2", "null", "null", TODOS);
        asignar(plan, 0, 0, 0, "").andExpect(status().isOk());
        crearSucursal().andExpect(status().isOk());
        crearSucursal().andExpect(status().isOk());

        JsonNode rechazo = json(crearSucursal().andExpect(status().isConflict()));
        assertThat(rechazo.get("codigo").asString()).isEqualTo("LIMITE_DEL_PLAN");
        assertThat(rechazo.get("detail").asString()).isEqualTo("Tu plan incluye 2 sucursales y ya llegaste a ese límite. Para abrir otra, pide que te lo amplíen.");

        asignar(plan, 1, 0, 0, "").andExpect(status().isOk());
        crearSucursal().andExpect(status().isOk());
        crearSucursal().andExpect(status().isConflict());
        assertThat(miPlan().get("plan").get("sucursales").get("maximo").asInt()).isEqualTo(3);
    }

    @Test
    void elUltimoLugarLoOcupaUnoSoloAunqueLleguenALaVez() throws Exception {
        asignar(crearPlan("3", "null", "null", TODOS), 0, 0, 0, "").andExpect(status().isOk());
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> respuestas = IntStream.range(0, 8).mapToObj(i -> hilos.submit(() -> {
                salida.await();
                return crearSucursal().andReturn().getResponse().getStatus();
            })).toList();
            salida.countDown();
            for (Future<Integer> respuesta : respuestas) {
                assertThat(respuesta.get(30, TimeUnit.SECONDS)).isIn(200, 409);
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sucursales WHERE gimnasio_id = ?", Integer.class, gimnasio)).isEqualTo(3);
    }

    @Test
    void elPersonalCuentaAlAdministradorYDesactivarLiberaUnLugar() throws Exception {
        asignar(crearPlan("null", "2", "null", TODOS), 0, 0, 0, "").andExpect(status().isOk());
        String recepcionista = json(registrarPersonal().andExpect(status().isOk())).get("id").asString();
        assertThat(json(registrarPersonal().andExpect(status().isConflict())).get("codigo").asString()).isEqualTo("LIMITE_DEL_PLAN");

        pedir(delete("/api/personal/" + recepcionista), admin.token()).andExpect(status().is2xxSuccessful());
        registrarPersonal().andExpect(status().isOk());
    }

    @Test
    void losSociosSeCuentanPorMembresiaVigente() throws Exception {
        asignar(crearPlan("null", "null", "1", TODOS), 0, 0, 0, "").andExpect(status().isOk());
        socioConMembresia(HOY.minusDays(1));
        registrarSocio().andExpect(status().isOk());

        socioConMembresia(HOY);
        assertThat(json(registrarSocio().andExpect(status().isConflict())).get("detail").asString()).contains("1 socio con membresía vigente");
        assertThat(miPlan().get("plan").get("socios").get("usados").asInt()).isEqualTo(1);
    }

    @Test
    void bajarDePlanNoBorraNadaSoloImpideCrearMas() throws Exception {
        for (int i = 0; i < 3; i++) {
            crearSucursal().andExpect(status().isOk());
        }
        asignar(crearPlan("1", "null", "null", TODOS), 0, 0, 0, "").andExpect(status().isOk());
        JsonNode sucursales = json(pedir(get("/api/sucursales"), admin.token()).andExpect(status().isOk()));
        assertThat(sucursales.size()).isEqualTo(3);
        pedir(put("/api/sucursales/" + sucursales.get(0).get("id").asString()).content(sucursalJson()), admin.token()).andExpect(status().isOk());
        crearSucursal().andExpect(status().isConflict());
    }

    @Test
    void unaParteQueElPlanNoTraeNoSeUsaNiLlamandoALaApi() throws Exception {
        UUID plan = crearPlan("null", "null", "null", "\"RUTINAS\"");
        asignar(plan, 0, 0, 0, "").andExpect(status().isOk());
        String movimiento = "{\"concepto\":\"Luz\",\"monto\":10,\"tipo\":\"gasto\",\"metodo\":\"Efectivo\",\"categoria\":\"Servicios\"}";

        JsonNode rechazo = json(pedir(post("/api/finanzas").content(movimiento), admin.token()).andExpect(status().isForbidden()));
        assertThat(rechazo.get("codigo").asString()).isEqualTo("FUERA_DEL_PLAN");
        assertThat(rechazo.get("detail").asString()).isEqualTo("Finanzas no viene en el plan de este gimnasio.");
        pedir(get("/api/finanzas"), admin.token()).andExpect(status().isOk());

        asignar(plan, 0, 0, 0, "\"FINANZAS\"").andExpect(status().isOk());
        assertThat(pedir(post("/api/finanzas").content(movimiento), admin.token()).andReturn().getResponse().getStatus()).isBetween(200, 299);
        assertThat(textos(json(pedir(get("/api/suscripcion/modulos"), crearCuenta(gimnasio, "ROLE_RECEPCIONISTA").token())).get("modulos")))
                .containsExactly("FINANZAS", "RUTINAS");
    }

    @Test
    void sinTiendaLaAppNoRecibeProductosPeroElInventarioSigueAhi() throws Exception {
        jdbc.update("INSERT INTO productos_inventario (gimnasio_id, nombre, categoria, precio, stock) VALUES (?, 'Agua', 'Bebidas', 20, 5)", gimnasio);
        assertThat(json(pedir(get("/api/inventario/catalogo"), admin.token())).size()).isEqualTo(1);
        asignar(crearPlan("null", "null", "null", ""), 0, 0, 0, "").andExpect(status().isOk());
        assertThat(json(pedir(get("/api/inventario/catalogo"), admin.token()).andExpect(status().isOk())).size()).isZero();
        assertThat(json(pedir(get("/api/inventario"), admin.token()).andExpect(status().isOk())).size()).isEqualTo(1);
    }

    @Test
    void asignarPoneElPrecioDelPlanYConservaLosExtras() throws Exception {
        precio(gimnasio, "5", "NIO", "[{\"nombre\":\"Soporte\",\"monto\":2}]").andExpect(status().isOk());
        asignar(crearPlan("2", "3", "4", TODOS), 0, 0, 0, "").andExpect(status().isOk());
        assertThat(suscripcion(gimnasio).get("total").asDouble()).isEqualTo(32);
        assertThat(suscripcion(gimnasio).get("monedaCobro").asString()).isEqualTo("USD");
        assertThat(detalle(gimnasio).get("historial").toString()).contains("PLAN_CAMBIADO", "PRECIO_CAMBIADO");
        assertThat(deLaLista(gimnasio).get("plan").asString()).startsWith("Plan ");
    }

    @Test
    void subirElPrecioDelPlanAlcanzaSoloAQuienPagaElDelPlan() throws Exception {
        UUID plan = crearPlan("2", "null", "null", TODOS);
        UUID especial = crearGimnasio();
        asignar(plan, 0, 0, 0, "").andExpect(status().isOk());
        asignarA(especial, plan, 0, 0, 0, "").andExpect(status().isOk());
        precio(especial, "12", "USD", "[]").andExpect(status().isOk());

        editar(plan, "45", false).andExpect(status().isOk());
        assertThat(suscripcion(gimnasio).get("precioBase").asDouble()).isEqualTo(30);

        editar(plan, "30", false).andExpect(status().isOk());
        editar(plan, "50", true).andExpect(status().isOk());
        assertThat(suscripcion(gimnasio).get("precioBase").asDouble()).isEqualTo(50);
        assertThat(suscripcion(especial).get("precioBase").asDouble()).isEqualTo(12);
    }

    @Test
    void unPlanEnUsoNoSeEliminaYUnoRetiradoNoSeAsigna() throws Exception {
        UUID plan = crearPlan("2", "null", "null", TODOS);
        asignar(plan, 0, 0, 0, "").andExpect(status().isOk());
        pedir(delete("/api/plataforma/planes/" + plan), plataforma.token()).andExpect(status().isConflict());

        jdbc.update("UPDATE planes_plataforma SET activo = FALSE WHERE id = ?", plan);
        asignar(plan, 1, 0, 0, "").andExpect(status().isOk());
        asignarA(crearGimnasio(), plan, 0, 0, 0, "").andExpect(status().isBadRequest());

        pedir(put(ruta(gimnasio, "/suscripcion/plan")).content("{\"planId\":null}"), plataforma.token()).andExpect(status().isOk());
        assertThat(miPlan().get("plan").get("id").isNull()).isTrue();
        pedir(delete("/api/plataforma/planes/" + plan), plataforma.token()).andExpect(status().isNoContent());
    }

    @Test
    void soloLaPlataformaManejaLosPlanes() throws Exception {
        pedir(get("/api/plataforma/planes"), admin.token()).andExpect(status().isForbidden());
        pedir(put(ruta(gimnasio, "/suscripcion/plan")).content("{\"planId\":null}"), admin.token()).andExpect(status().isForbidden());
        pedir(get("/api/suscripcion/plan"), crearCuenta(gimnasio, "ROLE_RECEPCIONISTA").token()).andExpect(status().isForbidden());
    }

    @Test
    void unNombreRepetidoSeRechaza() throws Exception {
        UUID plan = crearPlan("2", "null", "null", TODOS);
        String nombre = jdbc.queryForObject("SELECT nombre FROM planes_plataforma WHERE id = ?", String.class, plan);
        assertThat(json(pedir(post("/api/plataforma/planes").content(planJson(nombre.toUpperCase(), "1", "1", "null", "null", TODOS, false)),
                plataforma.token()).andExpect(status().isConflict())).get("detail").asString()).isEqualTo("Ya hay un plan con ese nombre.");
        pedir(post("/api/plataforma/planes").content(planJson("Cero", "1", "0", "null", "null", TODOS, false)), plataforma.token())
                .andExpect(status().isBadRequest());
    }

    @Test
    void elGimnasioNuevoNaceConElPlanQueCompro() throws Exception {
        UUID plan = crearPlan("1", "2", "50", TODOS);
        String slug = "nuevo-" + UUID.randomUUID();
        JsonNode alta = json(pedir(post("/api/plataforma/gimnasios").content("""
                {"nombreComercial":"%s","correo":"a@integracion.test","telefono":"0000-0000","slug":"%s","planId":"%s",
                 "administrador":{"nombres":"Ana","apellidos":"Prueba","correo":"%s@integracion.test"},
                 "sucursalPrincipal":{"nombre":"Central","ubicacion":"Calle 1","capacidad":20,"horarioApertura":"06:00 AM","horarioCierre":"10:00 PM"}}
                """.formatted(slug, slug, plan, slug)), plataforma.token()).andExpect(status().isCreated()));
        JsonNode detalle = detalle(UUID.fromString(alta.get("gimnasioId").asString()));
        assertThat(detalle.get("plan").get("id").asString()).isEqualTo(plan.toString());
        assertThat(detalle.get("plan").get("sucursales").get("usados").asInt()).isEqualTo(1);
        assertThat(detalle.get("plan").get("personal").get("usados").asInt()).isEqualTo(1);
        assertThat(detalle.get("suscripcion").get("precioBase").asDouble()).isEqualTo(30);
        assertThat(detalle.get("suscripcion").get("enPrueba").asBoolean()).isTrue();
    }

    // --- Ayudas ---

    private static String planJson(String nombre, String precio, String sucursales, String personal, String socios, String modulos, boolean aplicar) {
        return """
                {"nombre":"%s","precio":%s,"moneda":"USD","maxSucursales":%s,"maxPersonal":%s,"maxSocios":%s,
                 "modulos":[%s],"activo":true,"aplicarPrecio":%s}
                """.formatted(nombre, precio, sucursales, personal, socios, modulos, aplicar);
    }

    private UUID crearPlan(String sucursales, String personal, String socios, String modulos) throws Exception {
        return UUID.fromString(json(pedir(post("/api/plataforma/planes").content(
                planJson("Plan " + UUID.randomUUID(), "30", sucursales, personal, socios, modulos, false)), plataforma.token())
                .andExpect(status().isCreated())).get("id").asString());
    }

    private ResultActions editar(UUID plan, String precio, boolean aplicar) throws Exception {
        return pedir(put("/api/plataforma/planes/" + plan).content(
                planJson("Plan " + plan, precio, "2", "null", "null", TODOS, aplicar)), plataforma.token());
    }

    private ResultActions asignar(UUID plan, int sucursales, int personal, int socios, String modulos) throws Exception {
        return asignarA(gimnasio, plan, sucursales, personal, socios, modulos);
    }

    private ResultActions asignarA(UUID gimnasioId, UUID plan, int sucursales, int personal, int socios, String modulos) throws Exception {
        return pedir(put(ruta(gimnasioId, "/suscripcion/plan")).content("""
                {"planId":"%s","sucursalesAdicionales":%d,"personalAdicional":%d,"sociosAdicionales":%d,
                 "modulosAdicionales":[%s],"usarPrecioDelPlan":true}
                """.formatted(plan, sucursales, personal, socios, modulos)), plataforma.token());
    }

    private JsonNode miPlan() throws Exception {
        return json(pedir(get("/api/suscripcion/plan"), admin.token()).andExpect(status().isOk()));
    }

    private static String sucursalJson() {
        return "{\"nombre\":\"Sede %s\",\"ubicacion\":\"Calle 1\",\"capacidad\":20,\"horarioApertura\":\"06:00 AM\",\"horarioCierre\":\"10:00 PM\"}"
                .formatted(UUID.randomUUID().toString().substring(0, 8));
    }

    private ResultActions crearSucursal() throws Exception {
        return pedir(post("/api/sucursales").content(sucursalJson()), admin.token());
    }

    private ResultActions registrarPersonal() throws Exception {
        return pedir(post("/api/personal/registrar").content("""
                {"nombres":"Luis","apellidos":"Prueba","email":"%s@integracion.test","password":"%s","rol":"RECEPCIONISTA"}
                """.formatted(UUID.randomUUID(), CLAVE)), admin.token());
    }

    private ResultActions registrarSocio() throws Exception {
        return mvc.perform(post("/api/auth/register").header("Accept", PROBLEMA).header("Authorization", admin.token())
                .header("X-Gimnasio-Slug", "gym-" + gimnasio).header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                .contentType("application/json").content("""
                {"nombres":"Eva","apellidos":"Prueba","email":"%s@integracion.test","password":"%s"}
                """.formatted(UUID.randomUUID(), CLAVE)));
    }

    private void socioConMembresia(LocalDate vence) {
        UUID socio = socio(gimnasio, "Socio");
        Integer tipo = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) VALUES (?, ?, 30, 100) RETURNING id",
                Integer.class, gimnasio, "Mes " + UUID.randomUUID().toString().substring(0, 8));
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago) VALUES (?, ?, 100, 'Efectivo') RETURNING id",
                UUID.class, gimnasio, socio);
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?, ?, 'Activa')", gimnasio, socio, tipo, pago, vence.minusDays(30), vence);
    }

    private static List<String> textos(JsonNode lista) {
        return IntStream.range(0, lista.size()).mapToObj(i -> lista.get(i).asString()).toList();
    }
}
