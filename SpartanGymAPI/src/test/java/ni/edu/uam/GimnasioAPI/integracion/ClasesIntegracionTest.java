package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Clases de la semana con cupo: el socio aparta su lugar y nadie entra de más. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ClasesIntegracionTest extends GimnasioDePruebaBase {

    /** Dentro de dos días: a cualquier hora que corra la prueba, todavía no empezó. */
    private final LocalDate dia = FechaNegocio.hoy().plusDays(2);

    @Test
    void elSocioApartaSuLugarHastaQueSeLlena() throws Exception {
        String clase = crear("Spinning", centro, 1);
        cobrar(socio, mensual, "Efectivo", admin);
        Cuenta otro = conMembresia("Beto");

        JsonNode antes = sesion(cuentaSocio);
        assertThat(antes.get("ocupados").asInt()).isZero();
        assertThat(antes.get("miReserva").isNull()).isTrue();
        String reserva = json(reservar(clase, dia, null, cuentaSocio).andExpect(status().isOk())).get("id").asString();
        assertThat(sesion(cuentaSocio).get("miReserva").asString()).isEqualTo(reserva);
        reservar(clase, dia, null, cuentaSocio).andExpect(status().isConflict());
        reservar(clase, dia, null, otro).andExpect(status().isConflict());

        // La de otro no se toca; la propia sí, y su lugar queda libre.
        pedir(delete("/api/clases/reservas/" + reserva), otro.token()).andExpect(status().isNotFound());
        pedir(delete("/api/clases/reservas/" + reserva), cuentaSocio.token()).andExpect(status().isNoContent());
        reservar(clase, dia, null, otro).andExpect(status().isOk());
    }

    @Test
    void dosALaVezNoOcupanElMismoLugar() throws Exception {
        String clase = crear("Spinning", centro, 1);
        List<Cuenta> varios = List.of(conMembresia("Uno"), conMembresia("Dos"), conMembresia("Tres"), conMembresia("Cuatro"));
        var hilos = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Integer>> envios = varios.stream()
                    .map(quien -> (Callable<Integer>) () -> reservar(clase, dia, null, quien).andReturn().getResponse().getStatus()).toList();
            List<Integer> estados = new java.util.ArrayList<>();
            for (Future<Integer> uno : hilos.invokeAll(envios)) {
                estados.add(uno.get());
            }
            assertThat(estados).containsExactlyInAnyOrder(200, 409, 409, 409);
        } finally {
            hilos.shutdown();
        }
    }

    @Test
    void haceFaltaMembresiaQueCubraEseDia() throws Exception {
        String clase = crear("Yoga", centro, 10);
        reservar(clase, dia, null, cuentaSocio).andExpect(status().isBadRequest());
        String pago = cobrar(socio, mensual, "Efectivo", admin);
        jdbc.update("UPDATE membresias_socio SET fecha_vencimiento = ? WHERE pago_id = ?::uuid", dia.minusDays(1), pago);
        reservar(clase, dia, null, cuentaSocio).andExpect(status().isBadRequest());
        jdbc.update("UPDATE membresias_socio SET fecha_vencimiento = ? WHERE pago_id = ?::uuid", dia, pago);
        jdbc.update("UPDATE socios SET congelado_desde = ?, congelado_hasta = ? WHERE usuario_id = ?", FechaNegocio.hoy(), dia, socio);
        reservar(clase, dia, null, cuentaSocio).andExpect(status().isBadRequest());
        jdbc.update("UPDATE socios SET congelado_desde = NULL, congelado_hasta = NULL WHERE usuario_id = ?", socio);
        // Ese día de la semana no hay clase, o falta demasiado.
        reservar(clase, dia.plusDays(1), null, cuentaSocio).andExpect(status().isBadRequest());
        reservar(clase, dia.plusDays(7), null, cuentaSocio).andExpect(status().isBadRequest());
        reservar(clase, dia.minusDays(7), null, cuentaSocio).andExpect(status().isBadRequest());
        reservar(clase, dia, null, cuentaSocio).andExpect(status().isOk());
    }

    @Test
    void recepcionApuntaVeLaListaYMarcaQuienFue() throws Exception {
        String clase = crear("Yoga", centro, 10);
        cobrar(socio, mensual, "Efectivo", admin);
        reservar(clase, dia, socio, recepcion).andExpect(status().isOk());
        JsonNode lista = leer("/api/clases/" + clase + "/reservas?fecha=" + dia, recepcion);
        assertThat(lista.get(0).get("socio").asString()).isEqualTo("Ana Prueba");
        String reserva = lista.get(0).get("id").asString();
        pedir(put("/api/clases/reservas/" + reserva + "/asistencia").content("{\"asistio\":true}"), recepcion.token()).andExpect(status().isNoContent());
        assertThat(leer("/api/clases/" + clase + "/reservas?fecha=" + dia, recepcion).get(0).get("asistio").asBoolean()).isTrue();
        // El socio no apunta a otros ni ve la lista.
        reservar(clase, dia, UUID.randomUUID(), cuentaSocio).andExpect(status().isForbidden());
        pedir(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/clases/" + clase + "/reservas?fecha=" + dia), cuentaSocio.token())
                .andExpect(status().isForbidden());
    }

    @Test
    void cadaQuienVeLasDeSuSucursalYSuGimnasio() throws Exception {
        String delNorte = crear("Boxeo", norte, 10);
        crear("Yoga", centro, 10);
        cobrar(socio, mensual, "Efectivo", admin);
        for (Cuenta quien : List.of(cuentaSocio, recepcion)) {
            assertThat(leer("/api/clases", quien).size()).isEqualTo(1);
            assertThat(leer("/api/clases", quien).get(0).get("nombre").asString()).isEqualTo("Yoga");
        }
        reservar(delNorte, dia, null, cuentaSocio).andExpect(status().isNotFound());
        assertThat(leer("/api/clases", admin).size()).isEqualTo(2);

        Cuenta ajeno = crearCuenta(crearGimnasio(), "ROLE_ADMIN");
        assertThat(leer("/api/clases", ajeno).size()).isZero();
        pedir(delete("/api/clases/" + delNorte), ajeno.token()).andExpect(status().isNotFound());
        mandar("/api/clases", cuerpo("Robada", centro, 5), ajeno).andExpect(status().isNotFound());
    }

    @Test
    void alQuitarLaClaseSeAvisaAQuienTeniaLugar() throws Exception {
        String clase = crear("Yoga", centro, 2);
        cobrar(socio, mensual, "Efectivo", admin);
        reservar(clase, dia, null, cuentaSocio).andExpect(status().isOk());
        mandar("/api/clases", cuerpo("Mal", centro, 0), admin).andExpect(status().isBadRequest());
        mandar("/api/clases", cuerpo("De recepción", centro, 5), recepcion).andExpect(status().isForbidden());
        pedir(put("/api/clases/" + clase).content(cuerpo("Yoga suave", centro, 3)), admin.token()).andExpect(status().isOk());
        assertThat(sesion(cuentaSocio).get("nombre").asString()).isEqualTo("Yoga suave");

        pedir(delete("/api/clases/" + clase), admin.token()).andExpect(status().isNoContent());

        assertThat(leer("/api/clases", cuentaSocio).size()).isZero();
        assertThat(leer("/api/operacion/notificaciones", cuentaSocio).toString()).contains("Yoga suave");
    }

    private Cuenta conMembresia(String nombre) throws Exception {
        Cuenta cuenta = socio(gimnasio, centro, nombre);
        cobrar(cuenta.id(), mensual, "Efectivo", admin);
        return cuenta;
    }

    private JsonNode sesion(Cuenta quien) throws Exception {
        return leer("/api/clases", quien).get(0);
    }

    private String crear(String nombre, UUID sucursal, int cupo) throws Exception {
        return json(mandar("/api/clases", cuerpo(nombre, sucursal, cupo), admin).andExpect(status().isOk())).get("id").asString();
    }

    private String cuerpo(String nombre, UUID sucursal, int cupo) {
        return "{\"nombre\":\"%s\",\"sucursalId\":\"%s\",\"instructor\":\"Luis\",\"diaSemana\":%d,\"hora\":\"18:00\",\"minutos\":60,\"cupo\":%d}"
                .formatted(nombre, sucursal, dia.getDayOfWeek().getValue(), cupo);
    }

    private ResultActions reservar(String clase, LocalDate fecha, UUID socioId, Cuenta quien) throws Exception {
        return mandar("/api/clases/" + clase + "/reservas", "{\"fecha\":\"%s\"%s}".formatted(fecha,
                socioId == null ? "" : ",\"socioId\":\"" + socioId + "\""), quien);
    }
}
