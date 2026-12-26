package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.AccionHistorial;
import ni.edu.uam.GimnasioAPI.util.Permiso;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Permisos a medida: un puesto le quita cosas a un rol, nunca le agrega. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class PuestosIntegracionTest extends GimnasioDePruebaBase {

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping endpoints;

    @BeforeEach
    void elAdministradorTambienEsPersonal() {
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Dueña', 'Prueba')", admin.id(), gimnasio);
    }

    @Test
    void laCajeraCobraPeroNoVendeNiVeLaCaja() throws Exception {
        dar(recepcion, puesto("Cajera", "ROLE_RECEPCIONISTA", "\"COBRAR\""));

        cobrar(socio, mensual, "Efectivo", recepcion);
        mandar("/api/ventas/productos", "{}", recepcion).andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        pedir(get("/api/caja"), recepcion.token()).andExpect(status().isForbidden());
        // Escribir la dirección de otra forma no se salta el permiso.
        pedir(get(java.net.URI.create("/api/%63aja")), recepcion.token()).andExpect(status().isForbidden());
        assertThat(leer("/api/puestos/mio", recepcion).get("permisos").toString()).isEqualTo("[\"COBRAR\"]");
        assertThat(leer("/api/puestos/mio", admin).get("todo").asBoolean()).isTrue();
    }

    @Test
    void cambiarElPuestoValeAlMomento() throws Exception {
        String cajera = puesto("Cajera", "ROLE_RECEPCIONISTA", "\"COBRAR\"");
        dar(recepcion, cajera);
        pedir(put("/api/puestos/" + cajera).content("{\"nombre\":\"Cajera\",\"permisos\":[\"CAJA\"]}"), admin.token()).andExpect(status().isOk());
        pedir(get("/api/caja"), recepcion.token()).andExpect(status().isOk());
        mandar("/api/pagos/renovar", "{}", recepcion).andExpect(status().isForbidden());
    }

    @Test
    void unEncargadoConPuestoNoPuedeDarseMasPermisos() throws Exception {
        Cuenta encargado = personal(gimnasio, null, "ROLE_ADMIN");
        String puesto = puesto("Encargado", "ROLE_ADMIN", "\"FINANZAS\",\"SOCIOS\",\"HISTORIAL\"");
        dar(encargado, puesto);

        pedir(get("/api/finanzas"), encargado.token()).andExpect(status().isOk());
        pedir(get("/api/historial"), encargado.token()).andExpect(status().isOk());
        pedir(get("/api/reportes/resumen"), encargado.token()).andExpect(status().isForbidden());
        pedir(get("/api/puestos"), encargado.token()).andExpect(status().isForbidden());
        pedir(get("/api/claves"), encargado.token()).andExpect(status().isForbidden());
        pedir(put("/api/puestos/" + puesto).content("{\"nombre\":\"X\",\"permisos\":[]}"), encargado.token()).andExpect(status().isForbidden());
        pedir(patch("/api/personal/" + encargado.id() + "/rol").content("{\"rol\":\"ROLE_ADMIN\"}"), encargado.token()).andExpect(status().isForbidden());
        // Tampoco entrando con la cuenta de otro.
        pedir(put("/api/usuarios/" + recepcion.id() + "/password").content("{\"password\":\"" + CLAVE + "\"}"), encargado.token())
                .andExpect(status().isForbidden());
        pedir(put("/api/usuarios/" + socio + "/password").content("{\"password\":\"" + CLAVE + "\"}"), encargado.token())
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void siempreQuedaAlguienQuePuedeTodo() throws Exception {
        Cuenta encargado = personal(gimnasio, null, "ROLE_ADMIN");
        String puesto = puesto("Encargado", "ROLE_ADMIN", "\"FINANZAS\"");
        dar(encargado, puesto);
        // Queda otro administrador, pero limitado: no cuenta.
        pedir(patch("/api/personal/" + admin.id() + "/puesto").content("{\"puestoId\":\"" + puesto + "\"}"), admin.token()).andExpect(status().isConflict());
        pedir(delete("/api/personal/" + admin.id()), admin.token()).andExpect(status().isConflict());
        // Darle el rol completo le quita el límite.
        pedir(patch("/api/personal/" + encargado.id() + "/rol").content("{\"rol\":\"ROLE_ADMIN\"}"), admin.token()).andExpect(status().isOk());
        assertThat(leer("/api/puestos/mio", encargado).get("todo").asBoolean()).isTrue();
    }

    @Test
    void unPuestoNoDaLoQueElRolNoTiene() throws Exception {
        mandar("/api/puestos", "{\"nombre\":\"Vivo\",\"rol\":\"ROLE_ENTRENADOR\",\"permisos\":[\"FINANZAS\"]}", admin).andExpect(status().isBadRequest());
        mandar("/api/puestos", "{\"nombre\":\"Vivo\",\"rol\":\"ROLE_SUPERADMIN\",\"permisos\":[]}", admin).andExpect(status().isBadRequest());
        mandar("/api/puestos", "{\"nombre\":\"Vivo\",\"rol\":\"ROLE_ADMIN\",\"permisos\":[\"INVENTADO\"]}", admin).andExpect(status().isBadRequest());
    }

    @Test
    void unPuestoEnUsoNoSeQuitaYElNombreNoSeRepite() throws Exception {
        String puesto = puesto("Cajera", "ROLE_RECEPCIONISTA", "\"COBRAR\"");
        dar(recepcion, puesto);
        pedir(delete("/api/puestos/" + puesto), admin.token()).andExpect(status().isConflict());
        mandar("/api/puestos", "{\"nombre\":\"cajera\",\"rol\":\"ROLE_ADMIN\",\"permisos\":[]}", admin).andExpect(status().isConflict());
        pedir(patch("/api/personal/" + recepcion.id() + "/rol").content("{\"rol\":\"ROLE_RECEPCIONISTA\"}"), admin.token()).andExpect(status().isOk());
        pedir(delete("/api/puestos/" + puesto), admin.token()).andExpect(status().isNoContent());
    }

    @Test
    void cadaGimnasioConSusPuestos() throws Exception {
        String puesto = puesto("Cajera", "ROLE_RECEPCIONISTA", "\"COBRAR\"");
        UUID otro = crearGimnasio();
        Cuenta ajeno = crearCuenta(otro, "ROLE_ADMIN");
        Cuenta suyo = personal(otro, null, "ROLE_RECEPCIONISTA");
        assertThat(leer("/api/puestos", ajeno).get("puestos")).isEmpty();
        pedir(put("/api/puestos/" + puesto).content("{\"nombre\":\"Mío\",\"permisos\":[]}"), ajeno.token()).andExpect(status().isNotFound());
        pedir(delete("/api/puestos/" + puesto), ajeno.token()).andExpect(status().isNotFound());
        pedir(patch("/api/personal/" + suyo.id() + "/puesto").content("{\"puestoId\":\"" + puesto + "\"}"), ajeno.token()).andExpect(status().isNotFound());
        pedir(get("/api/puestos"), recepcion.token()).andExpect(status().isForbidden());
        pedir(get("/api/puestos/mio"), cuentaSocio.token()).andExpect(status().isForbidden());
    }

    /** Un endpoint nuevo que cambia algo tiene que decir qué permiso pide y cómo sale en el historial. */
    @Test
    void todoLoQueCambiaAlgoEstaClasificado() {
        Set<String> sinHistorial = new TreeSet<>();
        Set<String> soloSinPuesto = new TreeSet<>();
        Set<String> yaNoExisten = new TreeSet<>(AccionHistorial.NO_SE_ANOTA);
        endpoints.getHandlerMethods().keySet().forEach(info -> info.getPatternValues().forEach(ruta -> {
            for (RequestMethod metodo : info.getMethodsCondition().getMethods()) {
                String cual = metodo + " " + ruta;
                yaNoExisten.remove(cual);
                if (metodo == RequestMethod.GET || !ruta.startsWith("/api/") || ruta.startsWith("/api/plataforma")) {
                    continue;
                }
                if (!ruta.startsWith("/api/auth/") && !AccionHistorial.NO_SE_ANOTA.contains(cual) && AccionHistorial.de(metodo.name(), ruta).isEmpty()) {
                    sinHistorial.add(cual);
                }
                if (Permiso.para(metodo.name(), ruta).exige() == Permiso.Exigencia.SIN_PUESTO) {
                    soloSinPuesto.add(cual);
                }
            }
        }));
        assertThat(sinHistorial).isEmpty();
        assertThat(yaNoExisten).isEmpty();
        assertThat(soloSinPuesto).allMatch(cual -> cual.contains("/api/personal/") || cual.contains("/api/puestos") || cual.contains("/api/claves")
                || cual.contains("/api/fiscal/datos") || cual.contains("/api/fiscal/series") || cual.contains("/api/puerta/")
                || cual.contains("/api/suscripcion"));
    }

    private String puesto(String nombre, String rol, String permisos) throws Exception {
        return json(mandar("/api/puestos", "{\"nombre\":\"%s\",\"rol\":\"%s\",\"permisos\":[%s]}".formatted(nombre, rol, permisos), admin)
                .andExpect(status().isCreated())).get("id").asString();
    }

    private void dar(Cuenta quien, String puesto) throws Exception {
        pedir(patch("/api/personal/" + quien.id() + "/puesto").content("{\"puestoId\":\"" + puesto + "\"}"), admin.token())
                .andExpect(status().isOk()).andExpect(jsonPath("$.puestoId").value(puesto));
    }
}
