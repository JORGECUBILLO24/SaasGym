package ni.edu.uam.GimnasioAPI.demo;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * Las filas del gimnasio demo. Solo hace INSERT, y todos llevan su gimnasio_id: no modifica ni borra
 * nada. Las fechas cuelgan del día en que se ejecuta, en la zona del gimnasio.
 */
final class DatosDemo {

    static final String SLUG = "gimnasio-demo";
    private static final String NOMBRE = "Gimnasio Demo";
    private static final String DOMINIO = "@demo.saasgym.test";
    /** Días de historia, contando hoy. */
    private static final int HISTORIA = 90;

    private record Sede(UUID id, String recepcion, UUID recepcionista, List<UUID> entrenadores, List<Socio> socios) {}

    private record Plan(int id, int dias, BigDecimal precio) {}

    private record Socio(int numero, UUID id, String nombre, Sede sede, LocalDate alta, LocalDate vence, UUID entrenador) {}

    private record Producto(UUID id, String nombre, BigDecimal precio) {}

    private final JdbcTemplate jdbc;
    private final String passwordHash;
    private final UUID gimnasio = UUID.randomUUID();
    private final LocalDateTime ahora = FechaNegocio.ahora();
    private final LocalDate hoy = ahora.toLocalDate();
    /** Semilla fija: dos cargas del mismo día dan los mismos datos. */
    private final Random azar = new Random(2026);
    private int ventas;
    private int asistencias;
    private int pagos;

    DatosDemo(JdbcTemplate jdbc, String passwordHash) {
        this.jdbc = jdbc;
        this.passwordHash = passwordHash;
    }

    /** @return false si ya existía, sin haber escrito nada. Debe llamarse dentro de una transacción. */
    boolean cargar() {
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM gimnasios WHERE LOWER(BTRIM(slug)) = ?)", Boolean.class, SLUG))) {
            return false;
        }
        gimnasio();
        Sede centro = sede("Sucursal Centro", "Managua, barrio de ejemplo", 120, true, "recepcion.centro");
        Sede masaya = sede("Sucursal Masaya", "Masaya, barrio de ejemplo", 70, false, "recepcion.masaya");
        UUID admin = personal("admin", "ROLE_ADMIN", "Gabriela", "Ruiz Demo", null, centro.id());
        entrenador(centro, "entrenador1", "Marvin", "Téllez", "Fuerza");
        entrenador(centro, "entrenador2", "Kenia", "Obando", "Hipertrofia");
        entrenador(masaya, "entrenador3", "Bryan", "Calero", "Acondicionamiento");

        socios(centro, masaya);
        rutinas(centro, masaya);
        tienda(centro);
        tienda(masaya);
        gastos(centro, 3500, 1200);
        gastos(masaya, 2500, 700);
        mensajes(centro, masaya);
        avisos(admin);
        return true;
    }

    List<String> resumen() {
        return List.of(
                "Gimnasio Demo cargado (slug " + SLUG + ", sin cobro).",
                "2 sucursales, 6 cuentas de personal, 30 socios (20 activos, 5 por vencer, 5 vencidos).",
                pagos + " pagos, " + asistencias + " asistencias, 12 productos y " + ventas + " ventas.",
                "Cuentas (todas con la contraseña de DEMO_PASSWORD):",
                "  admin" + DOMINIO,
                "  recepcion.centro" + DOMINIO + ", recepcion.masaya" + DOMINIO,
                "  entrenador1" + DOMINIO + ", entrenador2" + DOMINIO + ", entrenador3" + DOMINIO,
                "  socio01" + DOMINIO + " a socio30" + DOMINIO);
    }

    private void gimnasio() {
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, telefono, slug, fecha_alta, activo, moneda) "
                        + "VALUES (?, ?, ?, '5550-0100', ?, ?, TRUE, 'NIO')",
                gimnasio, NOMBRE, "contacto" + DOMINIO, SLUG, utc(hoy.minusDays(HISTORIA), 9, 0));
        jdbc.update("INSERT INTO configuracion_app (gimnasio_id, id, configuracion_json) VALUES (?, 1, ?)", gimnasio,
                "{\"gymName\":\"" + NOMBRE + "\",\"email\":\"contacto" + DOMINIO + "\",\"phone\":\"5550-0100\","
                        + "\"currency\":\"NIO\",\"taxRate\":\"0\",\"theme\":\"system\",\"themeSource\":\"system\","
                        + "\"accentColor\":\"#1f5cb8\",\"accentHoverColor\":\"#174a97\",\"accentSoftColor\":\"#0b2347\"}");
    }

    private Sede sede(String nombre, String ubicacion, int capacidad, boolean principal, String recepcion) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO sucursales (id, gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, "
                        + "horario_cierre, dias_atencion, principal, fecha_creacion) "
                        + "VALUES (?, ?, ?, ?, ?, '06:00', '20:00', 'LU,MA,MI,JU,VI,SA', ?, ?)",
                id, gimnasio, nombre, ubicacion, capacidad, principal, utc(hoy.minusDays(HISTORIA), 9, 0));
        UUID recepcionista = personal(recepcion, "ROLE_RECEPCIONISTA", principal ? "Yahoska" : "Darling",
                principal ? "Pérez Demo" : "Gaitán Demo", null, id);
        return new Sede(id, recepcion + DOMINIO, recepcionista, new ArrayList<>(), new ArrayList<>());
    }

    private void entrenador(Sede sede, String cuenta, String nombres, String apellidos, String especialidad) {
        sede.entrenadores().add(personal(cuenta, "ROLE_ENTRENADOR", nombres, apellidos, especialidad, sede.id()));
    }

    private UUID usuario(String cuenta, String rol, LocalDateTime creado) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo, fecha_creacion) "
                        + "VALUES (?, ?, ?, ?, (SELECT id FROM roles WHERE nombre = ?), TRUE, ?)",
                id, gimnasio, cuenta + DOMINIO, passwordHash, rol, creado);
        return id;
    }

    private UUID personal(String cuenta, String rol, String nombres, String apellidos, String especialidad, UUID sucursal) {
        UUID id = usuario(cuenta, rol, utc(hoy.minusDays(HISTORIA), 9, 0));
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos, especialidad, sucursal_id) "
                + "VALUES (?, ?, ?, ?, ?, ?)", id, gimnasio, nombres, apellidos, especialidad, sucursal);
        return id;
    }

    private Plan plan(String nombre, int dias, int precio, String beneficios) {
        int id = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio, beneficios, "
                + "incluye_comidas, incluye_foto_fisico) VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Integer.class, gimnasio, nombre, dias, precio, beneficios, dias >= 30, dias > 30);
        return new Plan(id, dias, BigDecimal.valueOf(precio));
    }

    /** Del 1 al 20 al día, del 21 al 25 por vencer y del 26 al 30 vencidos. */
    private void socios(Sede centro, Sede masaya) {
        String[] nombres = ("María José,Carlos,Ana Lucía,Luis,Daniela,Jorge,Fernanda,Miguel,Valeria,Andrés,Karla,Diego,"
                + "Paola,Mario,Sofía,Héctor,Camila,Ricardo,Mariela,Erick,Alejandra,Julio,Nadia,Ramón,Tatiana,Wilmer,"
                + "Rosa,Osmar,Heydi,Norlan").split(",");
        String[] apellidos = ("Gutiérrez,Martínez,López,Hernández,Zeledón,Aguilar,Obregón,Morales,Cuadra,Altamirano,"
                + "Blandón,Espinoza,Talavera,Montenegro,Bermúdez").split(",");
        Plan mensual = plan("Mensual", 30, 900, "Acceso a la sucursal y rutina personalizada.");
        plan("Quincenal", 15, 500, "Quince días de acceso.");
        Plan trimestral = plan("Trimestral", 90, 2400, "Tres meses con precio rebajado.");
        Plan semestral = plan("Semestral", 180, 4500, "Seis meses en cualquiera de las sucursales.");
        String[] metodos = {"Efectivo", "Efectivo", "Tarjeta", "Transferencia"};
        int[] vencidoHace = {3, 8, 14, 22, 33};

        for (int i = 0; i < 30; i++) {
            Sede sede = i % 3 == 2 ? masaya : centro;
            Plan plan = i == 3 || i == 11 ? trimestral : i == 7 ? semestral : mensual;
            boolean activo = i < 25;
            LocalDate vence = i >= 25 ? hoy.minusDays(vencidoHace[i - 25])
                    : i >= 20 ? hoy.plusDays(i - 18)
                    : plan == trimestral ? hoy.plusDays(70 + i)
                    : plan == semestral ? hoy.plusDays(170)
                    : hoy.plusDays(9 + (i * 7) % 20);

            // La membresía vigente y las anteriores que caen en los tres meses: unos son más nuevos que otros.
            List<LocalDate> inicios = new ArrayList<>();
            inicios.add(vence.minusDays(plan.dias()));
            int maximo = i % 5 == 0 ? 1 : i % 5 == 1 ? 2 : 3;
            while (inicios.size() < maximo && !inicios.get(0).minusDays(plan.dias()).isBefore(hoy.minusDays(HISTORIA - 1))) {
                inicios.add(0, inicios.get(0).minusDays(plan.dias()));
            }
            LocalDate alta = inicios.get(0);

            UUID id = usuario(String.format("socio%02d", i + 1), "ROLE_SOCIO", utc(alta, 7, 0));
            UUID entrenador = i % 5 < 2 ? sede.entrenadores().get(i % sede.entrenadores().size()) : null;
            String apellido = apellidos[(i * 7 + 3) % apellidos.length] + " " + apellidos[(i * 4 + 1) % apellidos.length];
            jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, telefono, estado_acceso, "
                            + "sucursal_id, entrenador_asignado_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    id, gimnasio, nombres[i], apellido, String.format("5550-01%02d", i + 1),
                    activo ? "Activo" : "Inactivo", sede.id(), entrenador);
            Socio socio = new Socio(i + 1, id, nombres[i], sede, alta, vence, entrenador);
            sede.socios().add(socio);

            for (int k = 0; k < inicios.size(); k++) {
                LocalDate inicio = inicios.get(k);
                LocalDateTime cobrado = utc(inicio, 7 + (i + k) % 10, (i * 13) % 60);
                UUID pago = UUID.randomUUID();
                jdbc.update("INSERT INTO pagos (id, gimnasio_id, socio_id, monto, metodo_pago, numero_factura, "
                                + "fecha_transaccion, estado) VALUES (?, ?, ?, ?, ?, ?, ?, 'Confirmado')",
                        pago, gimnasio, id, plan.precio(), metodos[(i + k) % metodos.length],
                        factura("MEM", cobrado, ++pagos), cobrado);
                String estado = k < inicios.size() - 1 ? "Renovada" : activo ? "Activa" : "Vencida";
                jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, "
                                + "fecha_inicio, fecha_vencimiento, estado) VALUES (?, ?, ?, ?, ?, ?, ?)",
                        gimnasio, id, plan.id(), pago, inicio, inicio.plusDays(plan.dias()), estado);
            }
            asistencias(socio);
            if (i >= 20 && i < 25) {
                // El mismo texto que arma la tarea diaria: al encontrarlo no manda el correo de aviso.
                aviso(id, "VENCIMIENTO", "Membresía próxima a vencer", "Tu membresía vence el "
                        + vence.format(DateTimeFormatter.ofPattern("dd/MM")) + ". Renuévala en recepción", hoy.minusDays(1));
            } else if (!activo) {
                aviso(id, "alerta", "Membresía vencida",
                        "Tu membresía ha vencido. Acércate a recepción para renovarla.", vence.plusDays(1));
            }
        }
    }

    /** De dos a cuatro visitas por semana mientras tuvo membresía, de lunes a sábado. */
    private void asistencias(Socio socio) {
        int porSemana = 2 + socio.numero() % 3;
        List<Object[]> filas = new ArrayList<>();
        LocalDate hasta = socio.vence().isBefore(hoy) ? socio.vence() : hoy;
        for (LocalDate dia = socio.alta(); !dia.isAfter(hasta); dia = dia.plusDays(1)) {
            if (dia.getDayOfWeek().getValue() == 7 || azar.nextInt(6) >= porSemana) {
                continue;
            }
            LocalDateTime hora = dia.atTime(azar.nextBoolean() ? 6 + azar.nextInt(3) : 15 + azar.nextInt(3), azar.nextInt(60));
            if (hora.isBefore(ahora)) {
                filas.add(new Object[]{gimnasio, socio.id(), utc(hora)});
            }
        }
        jdbc.batchUpdate("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora, estado_acceso) "
                + "VALUES (?, ?, ?, 'Permitido')", filas);
        asistencias += filas.size();
    }

    private void rutinas(Sede... sedes) {
        String[][] planes = {
                {"Fuerza base", "Fuerza", "Piernas", "Pecho", "Espalda", "Hombros"},
                {"Hipertrofia de torso", "Hipertrofia", "Pecho", "Espalda", "Bíceps", "Tríceps"},
                {"Piernas y abdomen", "Resistencia", "Piernas", "Glúteos", "Abdomen"}};
        int numero = 0;
        for (Sede sede : sedes) {
            for (Socio socio : sede.socios()) {
                if (socio.entrenador() == null) {
                    continue;
                }
                String[] plan = planes[numero++ % planes.length];
                UUID rutina = UUID.randomUUID();
                jdbc.update("INSERT INTO rutinas (id, gimnasio_id, socio_id, entrenador_id, nombre, tipo_rutina, objetivo, "
                                + "fecha_asignacion, fecha_inicio, fecha_fin) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        rutina, gimnasio, socio.id(), socio.entrenador(), plan[0], plan[1],
                        "Constancia y buena técnica.", utc(socio.alta(), 10, 0), socio.alta(), socio.alta().plusDays(120));
                for (int i = 2; i < plan.length; i++) {
                    // Del catálogo común, solo se lee: el primero del grupo, con animación si la hay.
                    jdbc.update("INSERT INTO detalle_rutinas (rutina_id, ejercicio_id, gimnasio_id, series, repeticiones, "
                                    + "tipo_ejercicio, dia_semana, orden) SELECT ?, e.id, ?, 4, 10, 'Fuerza', ?, ? FROM ejercicios e "
                                    + "JOIN grupos_musculares g ON g.id = e.grupo_muscular_id WHERE g.nombre = ? "
                                    + "ORDER BY e.gif_url IS NULL, e.codigo, e.id LIMIT 1",
                            rutina, gimnasio, i < 4 ? 1 : 4, i - 1, plan[i]);
                }
            }
        }
    }

    /** Los productos de la sucursal y sus ventas de mostrador, con su ingreso en caja como hace la API. */
    private void tienda(Sede sede) {
        List<Producto> productos = List.of(
                producto(sede, "Agua 600 ml", "Bebidas", 25, 48),
                producto(sede, "Bebida isotónica", "Bebidas", 45, 30),
                producto(sede, "Shaker 700 ml", "Accesorios", 250, 14),
                producto(sede, "Guantes de entrenamiento", "Accesorios", 400, 9),
                producto(sede, "Creatina 300 g", "Suplementos", 1100, 11),
                producto(sede, "Proteína whey 2 lb", "Suplementos", 2200, 3));
        // Las bebidas salen mucho más que los suplementos.
        int[] salida = {0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5};
        String[] metodos = {"Efectivo", "Efectivo", "Tarjeta", "Transferencia"};
        for (int atras = HISTORIA - 1; atras >= 0; atras--) {
            LocalDateTime hora = hoy.minusDays(atras).atTime(7 + azar.nextInt(11), azar.nextInt(60));
            if (hora.getDayOfWeek().getValue() == 7 || azar.nextInt(100) >= 55 || !hora.isBefore(ahora)) {
                continue;
            }
            Producto producto = productos.get(salida[azar.nextInt(salida.length)]);
            int cantidad = producto.precio().intValue() < 100 ? 1 + azar.nextInt(3) : 1;
            BigDecimal total = producto.precio().multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP);
            String metodo = metodos[azar.nextInt(metodos.length)];
            Socio socio = azar.nextInt(10) < 7 ? sede.socios().get(azar.nextInt(sede.socios().size())) : null;
            if (socio != null && socio.alta().isAfter(hora.toLocalDate())) {
                socio = null;
            }
            LocalDateTime cobrado = utc(hora);
            String factura = factura("FAC", cobrado, ++ventas);
            UUID venta = UUID.randomUUID();
            jdbc.update("INSERT INTO ventas_productos (id, gimnasio_id, numero_factura, cliente_eventual, socio_id, "
                            + "sucursal_id, vendedor_id, cliente_nombre, metodo_pago, subtotal, impuesto, total, estado, "
                            + "fecha_creacion) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 'Completada', ?)",
                    venta, gimnasio, factura, socio == null, socio == null ? null : socio.id(), sede.id(),
                    sede.recepcionista(), socio == null ? "Cliente de mostrador" : socio.nombre(), metodo,
                    total, total, cobrado);
            jdbc.update("INSERT INTO detalle_ventas_productos (gimnasio_id, venta_id, producto_id, producto_nombre, "
                            + "cantidad, precio_unitario, total_linea) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    gimnasio, venta, producto.id(), producto.nombre(), cantidad, producto.precio(), total);
            movimiento(sede, "Venta de productos " + factura, total, "ingreso", metodo, "Venta de productos", cobrado);
        }
    }

    private Producto producto(Sede sede, String nombre, String categoria, int precio, int stock) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO productos_inventario (id, gimnasio_id, nombre, categoria, precio, stock, sucursal_id, "
                        + "fecha_creacion) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, gimnasio, nombre, categoria, precio, stock, sede.id(), utc(hoy.minusDays(HISTORIA), 9, 0));
        return new Producto(id, nombre, BigDecimal.valueOf(precio));
    }

    /** Solo gastos: las cuotas ya están en pagos y aquí se contarían dos veces. */
    private void gastos(Sede sede, int alquiler, int servicios) {
        for (int mes = 0; mes < 3; mes++) {
            LocalDate dia = hoy.minusDays(5 + 30L * mes);
            movimiento(sede, "Alquiler del local", BigDecimal.valueOf(alquiler), "gasto", "Transferencia", "Alquiler", utc(dia, 9, 0));
            movimiento(sede, "Luz, agua e internet", BigDecimal.valueOf(servicios), "gasto", "Transferencia", "Servicios", utc(dia, 9, 30));
        }
        movimiento(sede, "Mantenimiento de máquinas", BigDecimal.valueOf(800), "gasto", "Efectivo", "Mantenimiento",
                utc(hoy.minusDays(18), 11, 0));
    }

    private void movimiento(Sede sede, String concepto, BigDecimal monto, String tipo, String metodo, String categoria,
                            LocalDateTime cuando) {
        jdbc.update("INSERT INTO movimientos_financieros (gimnasio_id, concepto, monto, tipo, metodo, categoria, usuario, "
                        + "sucursal_id, fecha_transaccion) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                gimnasio, concepto, monto, tipo, metodo, categoria, sede.recepcion(), sede.id(), cuando);
    }

    /** Un chat con su entrenador para algunos socios activos; en dos queda una respuesta sin leer. */
    private void mensajes(Sede... sedes) {
        String[] textos = {
                "Hola, ¿a qué hora puedo pasar para revisar mi técnica?",
                "Hola. Mañana desde las 7 estoy en sala, pasá cuando querás.",
                "Perfecto, llego a las 7. ¿Caliento antes en la bicicleta?",
                "Sí, diez minutos suaves y después arrancamos."};
        List<Socio> conEntrenador = new ArrayList<>();
        for (Sede sede : sedes) {
            sede.socios().stream().filter(s -> s.entrenador() != null && !s.vence().isBefore(hoy))
                    .limit(3).forEach(conEntrenador::add);
        }
        int numero = 0;
        for (Socio socio : conEntrenador) {
            UUID conversacion = UUID.randomUUID();
            OffsetDateTime inicio = ahora.atZone(FechaNegocio.zona()).toOffsetDateTime()
                    .withOffsetSameInstant(ZoneOffset.UTC).minusDays(1 + numero).minusHours(2);
            jdbc.update("INSERT INTO conversaciones (id, gimnasio_id, socio_id, entrenador_id, creada_en, ultimo_mensaje_en) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    conversacion, gimnasio, socio.id(), socio.entrenador(), inicio, inicio.plusMinutes(36));
            for (int i = 0; i < textos.length; i++) {
                boolean delSocio = i % 2 == 0;
                OffsetDateTime enviado = inicio.plusMinutes(12L * i);
                boolean sinLeer = numero < 2 && i == textos.length - 1;
                jdbc.update("INSERT INTO mensajes_conversacion (id, gimnasio_id, conversacion_id, autor_id, autor_rol, texto, "
                                + "enviado_en, leido_en) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        UUID.randomUUID(), gimnasio, conversacion, delSocio ? socio.id() : socio.entrenador(),
                        delSocio ? "ROLE_SOCIO" : "ROLE_ENTRENADOR", textos[i], enviado,
                        sinLeer ? null : enviado.plusMinutes(5));
            }
            numero++;
        }
    }

    private void avisos(UUID admin) {
        aviso(null, "General", "Bienvenidos al Gimnasio Demo", "Este gimnasio y todos sus datos son de ejemplo.", hoy.minusDays(20));
        aviso(null, "General", "Horario de fin de semana", "El sábado abrimos de 6:00 a 20:00.", hoy.minusDays(3));
    }

    private void aviso(UUID usuario, String tipo, String titulo, String mensaje, LocalDate dia) {
        jdbc.update("INSERT INTO notificaciones (gimnasio_id, usuario_id, tipo, titulo, mensaje, fecha_creacion) "
                + "VALUES (?, ?, ?, ?, ?, ?)", gimnasio, usuario, tipo, titulo, mensaje, utc(dia, 8, 0));
    }

    private String factura(String prefijo, LocalDateTime cuando, int numero) {
        return prefijo + "-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT).format(cuando)
                + "-D" + String.format("%05d", numero);
    }

    private LocalDateTime utc(LocalDate dia, int hora, int minuto) {
        return utc(dia.atTime(hora, minuto));
    }

    /** Las columnas sin zona guardan la hora del servidor, que en producción es UTC. */
    private LocalDateTime utc(LocalDateTime delGimnasio) {
        return delGimnasio.atZone(FechaNegocio.zona()).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
