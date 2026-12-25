package ni.edu.uam.GimnasioAPI.util;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static java.util.Map.entry;

/** Cómo se llama cada cambio en el historial. Un endpoint nuevo que cambia algo va aquí o en {@link #NO_SE_ANOTA}. */
public final class AccionHistorial {

    private AccionHistorial() {
    }

    private static final Map<String, String> ACCIONES = Map.ofEntries(
            entry("POST /api/pagos/renovar", "Cobró una membresía"),
            entry("POST /api/membresias/comprar", "Cobró una membresía"),
            entry("POST /api/pagos/{idPago}/confirmar", "Confirmó un pago"),
            entry("POST /api/pagos/{idPago}/anular", "Anuló un cobro"),
            entry("POST /api/pagos/solicitudes/{id}/aprobar", "Aprobó una transferencia"),
            entry("POST /api/pagos/solicitudes/{id}/rechazar", "Rechazó una transferencia"),
            entry("POST /api/ventas/productos", "Hizo una venta"),
            entry("POST /api/ventas/productos/entrenador", "Hizo una venta"),
            entry("POST /api/ventas/productos/{id}/anular", "Anuló una venta"),
            entry("POST /api/ventas/productos/pedido/{codigo}/confirmar", "Entregó un pedido"),
            entry("POST /api/ventas/productos/pedido/{codigo}/cancelar", "Canceló un pedido"),
            entry("POST /api/finanzas", "Anotó un movimiento en Finanzas"),
            entry("POST /api/finanzas/{id}/anular", "Anuló un movimiento de Finanzas"),
            entry("POST /api/caja/cierres", "Cerró la caja"),
            entry("PUT /api/fiscal/datos", "Cambió los datos de facturación"),
            entry("PUT /api/fiscal/series/{sucursalId}", "Cambió la numeración de facturas"),
            entry("POST /api/fiscal/facturas", "Emitió una factura fiscal"),
            entry("POST /api/fiscal/facturas/{id}/anular", "Anuló una factura fiscal"),
            entry("PUT /api/socios/{socioId}", "Cambió los datos de un socio"),
            entry("POST /api/socios/{socioId}/congelar", "Congeló una membresía"),
            entry("POST /api/socios/{socioId}/reanudar", "Reanudó una membresía"),
            entry("PUT /api/socios/{id}/entrenador", "Asignó un entrenador"),
            entry("POST /api/socios/importaciones", "Importó socios"),
            entry("POST /api/socios/importaciones/{id}/deshacer", "Deshizo una importación de socios"),
            entry("POST /api/socios/importaciones/{id}/invitar", "Invitó a los socios importados"),
            entry("POST /api/usuarios/{usuarioId}/password-reset-link", "Envió un enlace para cambiar la contraseña"),
            entry("PUT /api/usuarios/{usuarioId}/password", "Puso una contraseña nueva"),
            entry("POST /api/usuarios/{usuarioId}/desbloquear", "Desbloqueó una cuenta"),
            entry("POST /api/auth/cambiar-password", "Cambió su contraseña"),
            entry("POST /api/personal/registrar", "Registró personal"),
            entry("PATCH /api/personal/{usuarioId}/rol", "Cambió el rol de alguien del personal"),
            entry("PATCH /api/personal/{usuarioId}/puesto", "Cambió el puesto de alguien del personal"),
            entry("PATCH /api/personal/{usuarioId}/sucursal", "Cambió la sucursal de alguien del personal"),
            entry("DELETE /api/personal/{usuarioId}", "Desactivó a alguien del personal"),
            entry("PUT /api/personal/me", "Cambió su perfil"),
            entry("POST /api/puestos", "Creó un puesto"),
            entry("PUT /api/puestos/{id}", "Cambió un puesto"),
            entry("DELETE /api/puestos/{id}", "Quitó un puesto"),
            entry("POST /api/claves", "Creó una clave de acceso"),
            entry("DELETE /api/claves/{id}", "Quitó una clave de acceso"),
            entry("POST /api/inventario", "Agregó un producto"),
            entry("PUT /api/inventario/{id}", "Cambió un producto"),
            entry("POST /api/inventario/{id}/ajuste-stock", "Ajustó existencias"),
            entry("DELETE /api/inventario/{id}", "Quitó un producto"),
            entry("POST /api/membresias/tipos", "Creó un plan de membresía"),
            entry("PUT /api/membresias/tipos/{id}", "Cambió un plan de membresía"),
            entry("PATCH /api/membresias/tipos/{id}/imagen", "Cambió la imagen de un plan"),
            entry("DELETE /api/membresias/tipos/{id}", "Quitó un plan de membresía"),
            entry("POST /api/rachas/recompensas", "Creó un premio por racha"),
            entry("PUT /api/rachas/recompensas/{id}", "Cambió un premio por racha"),
            entry("DELETE /api/rachas/recompensas/{id}", "Quitó un premio por racha"),
            entry("POST /api/clases", "Creó una clase"),
            entry("PUT /api/clases/{id}", "Cambió una clase"),
            entry("DELETE /api/clases/{id}", "Quitó una clase"),
            entry("POST /api/rutinas", "Creó una rutina"),
            entry("POST /api/rutinas/global", "Creó una rutina para todos"),
            entry("PUT /api/rutinas/{rutinaId}", "Cambió una rutina"),
            entry("PATCH /api/rutinas/{rutinaId}/imagen", "Cambió la imagen de una rutina"),
            entry("DELETE /api/rutinas/{rutinaId}", "Quitó una rutina"),
            entry("POST /api/catalogo/grupos-musculares", "Agregó un grupo muscular"),
            entry("POST /api/catalogo/ejercicios", "Agregó un ejercicio"),
            entry("POST /api/notificaciones/globales", "Envió un aviso a todos los socios"),
            entry("PUT /api/configuracion", "Cambió la configuración"),
            entry("PUT /api/pagina-gimnasio", "Cambió la página del gimnasio"),
            entry("POST /api/sucursales", "Creó una sucursal"),
            entry("PUT /api/sucursales/{id}", "Cambió una sucursal"),
            entry("PATCH /api/sucursales/{id}/principal", "Cambió la sucursal principal"),
            entry("DELETE /api/sucursales/{id}", "Quitó una sucursal"),
            entry("PUT /api/horario/general", "Cambió el horario"),
            entry("PUT /api/horario/dias/{fecha}", "Cambió el horario de un día"),
            entry("DELETE /api/horario/dias/{fecha}", "Quitó el horario especial de un día"),
            entry("POST /api/cuentas-bancarias", "Agregó una cuenta de banco"),
            entry("PUT /api/cuentas-bancarias/{id}", "Cambió una cuenta de banco"),
            entry("DELETE /api/cuentas-bancarias/{id}", "Quitó una cuenta de banco"));

    /** Lo que ya tiene su propia lista (entradas, reservas), no cambia nada o es del socio. */
    public static final Set<String> NO_SE_ANOTA = Set.of(
            "POST /api/asistencias/check-in", "POST /api/asistencia/check-in",
            "POST /api/asistencias/check-in-qr", "POST /api/asistencia/check-in-qr",
            "POST /api/asistencias/check-in-qr-web", "POST /api/asistencia/check-in-qr-web",
            "POST /api/asistencias/qr-validacion/estado", "POST /api/asistencia/qr-validacion/estado",
            "POST /api/puerta/entrada",
            "POST /api/clases/{id}/reservas", "DELETE /api/clases/reservas/{id}", "PUT /api/clases/reservas/{id}/asistencia",
            "POST /api/progreso", "POST /api/reportes/generar", "POST /api/socios/importaciones/revisar",
            "POST /api/conversaciones", "POST /api/conversaciones/{id}/mensajes", "POST /api/conversaciones/{id}/leido",
            "PUT /api/operacion/me/foto", "PATCH /api/operacion/notificaciones/{id}/leer",
            "PUT /api/socios/me/contacto", "PUT /api/socios/me/plan-siguiente", "DELETE /api/socios/me/plan-siguiente",
            "POST /api/pagos/mi-membresia", "POST /api/ventas/productos/pedido", "POST /api/ventas/productos/mi-compra",
            "POST /api/rutinas/{rutinaId}/ejercicios/{ejercicioId}/completar", "POST /api/entrenamientos/sincronizar",
            "POST /api/comidas", "POST /api/comidas/analizar", "DELETE /api/comidas/{id}", "POST /api/objetivo-fisico");

    public static Optional<String> de(String metodo, String patron) {
        return Optional.ofNullable(ACCIONES.get(metodo + " " + patron));
    }
}
