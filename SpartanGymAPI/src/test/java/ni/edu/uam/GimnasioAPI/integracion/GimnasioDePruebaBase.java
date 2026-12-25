package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Un gimnasio con sucursal, personal, un socio, un plan y un producto, y con el reloj de verdad. */
abstract class GimnasioDePruebaBase extends SuscripcionesPostgresBase {

    UUID gimnasio;
    UUID centro;
    UUID norte;
    Cuenta admin;
    Cuenta recepcion;
    Cuenta cuentaSocio;
    UUID socio;
    int mensual;
    UUID agua;

    @BeforeEach
    void prepararGimnasio() {
        FechaNegocio.restablecer();
        gimnasio = crearGimnasio();
        admin = crearCuenta(gimnasio, "ROLE_ADMIN");
        centro = sucursal(gimnasio, "Centro");
        norte = sucursal(gimnasio, "Norte");
        recepcion = recepcionista(gimnasio, centro);
        cuentaSocio = socio(gimnasio, centro, "Ana");
        socio = cuentaSocio.id();
        mensual = plan(gimnasio, "Mensual", 30, 900);
        agua = producto(gimnasio, centro, "Agua", 20, 5);
    }

    UUID sucursal(UUID gimnasioId, String nombre) {
        return jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '21:00') RETURNING id", UUID.class, gimnasioId, nombre);
    }

    Cuenta recepcionista(UUID gimnasioId, UUID sucursalId) {
        return personal(gimnasioId, sucursalId, "ROLE_RECEPCIONISTA");
    }

    Cuenta personal(UUID gimnasioId, UUID sucursalId, String rol) {
        Cuenta cuenta = crearCuenta(gimnasioId, rol);
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Luis', 'Prueba', ?)",
                cuenta.id(), gimnasioId, sucursalId);
        return cuenta;
    }

    Cuenta socio(UUID gimnasioId, UUID sucursalId, String nombre) {
        Cuenta cuenta = crearCuenta(gimnasioId, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, ?, 'Prueba', ?)",
                cuenta.id(), gimnasioId, nombre, sucursalId);
        return cuenta;
    }

    int plan(UUID gimnasioId, String nombre, int dias, int precio) {
        return jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, ?, ?, ?) RETURNING id", Integer.class, gimnasioId, nombre, dias, precio);
    }

    UUID producto(UUID gimnasioId, UUID sucursalId, String nombre, int precio, int stock) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO productos_inventario (id, gimnasio_id, nombre, categoria, precio, stock, sucursal_id) "
                + "VALUES (?, ?, ?, 'Bebidas', ?, ?, ?)", id, gimnasioId, nombre, precio, stock, sucursalId);
        return id;
    }

    ResultActions mandar(String ruta, String cuerpo, Cuenta quien) throws Exception {
        return pedir(post(ruta).content(cuerpo), quien.token());
    }

    JsonNode leer(String ruta, Cuenta quien) throws Exception {
        return json(pedir(get(ruta), quien.token()).andExpect(status().isOk()));
    }

    /** Cobra una membresía en recepción y devuelve el id del pago. */
    String cobrar(UUID socioId, int planId, String metodo, Cuenta quien) throws Exception {
        return json(mandar("/api/pagos/renovar", "{\"idSocio\":\"%s\",\"idTipoMembresia\":%d,\"metodoPago\":\"%s\"}"
                .formatted(socioId, planId, metodo), quien).andExpect(status().isOk())).get("id").asString();
    }

    String vender(UUID producto, int cantidad, String metodo, Cuenta quien) throws Exception {
        return json(mandar("/api/ventas/productos", """
                {"clienteEventual":true,"clienteNombre":"Mostrador","sucursalId":"%s","metodoPago":"%s","montoRecibido":10000,
                 "detalles":[{"productoId":"%s","cantidad":%d}]}""".formatted(centro, metodo, producto, cantidad), quien)
                .andExpect(status().isOk())).get("id").asString();
    }

    ResultActions anular(String ruta, String motivo, Cuenta quien) throws Exception {
        return mandar(ruta + "/anular", "{\"motivo\":\"" + motivo + "\"}", quien);
    }

    String membresiaDe(String pago) {
        return jdbc.queryForObject("SELECT estado FROM membresias_socio WHERE pago_id = ?::uuid", String.class, pago);
    }

    LocalDate venceLa(String pago) {
        return jdbc.queryForObject("SELECT fecha_vencimiento FROM membresias_socio WHERE pago_id = ?::uuid", LocalDate.class, pago);
    }

    int stock(UUID producto) {
        return jdbc.queryForObject("SELECT stock FROM productos_inventario WHERE id = ?", Integer.class, producto);
    }

    static BigDecimal decimal(JsonNode nodo) {
        return nodo.decimalValue();
    }
}
