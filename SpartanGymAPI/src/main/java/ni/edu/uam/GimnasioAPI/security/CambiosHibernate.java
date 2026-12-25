package ni.edu.uam.GimnasioAPI.security;

import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManagerFactory;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.models.*;
import org.hibernate.Hibernate;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Lee de Hibernate qué decía y qué dice cada campo. Solo los campos de {@link #CAMPOS}: lo que no está ahí
 * (contraseñas, fotos, medidas) no llega nunca al historial.
 */
@Component
@RequiredArgsConstructor
public class CambiosHibernate implements PostUpdateEventListener, PostInsertEventListener, PostDeleteEventListener {

    private static final Map<Class<?>, Map<String, String>> CAMPOS = Map.of(
            Socio.class, Map.of("nombres", "Nombres", "apellidos", "Apellidos", "telefono", "Teléfono", "cedula", "Cédula",
                    "direccion", "Dirección", "estadoAcceso", "Acceso", "sucursal", "Sucursal", "entrenadorAsignado", "Entrenador",
                    "congeladoHasta", "Congelado hasta"),
            Personal.class, Map.of("nombres", "Nombres", "apellidos", "Apellidos", "telefono", "Teléfono", "especialidad", "Especialidad",
                    "sucursal", "Sucursal"),
            Usuario.class, Map.of("email", "Correo", "rol", "Rol", "activo", "Cuenta activa"),
            TipoMembresia.class, Map.of("nombre", "Nombre", "precio", "Precio", "duracionDias", "Días", "beneficios", "Beneficios"),
            ProductoInventario.class, Map.of("nombre", "Nombre", "categoria", "Categoría", "precio", "Precio", "stock", "Existencias",
                    "sucursal", "Sucursal", "descripcion", "Descripción", "unidad", "Unidad", "vendible", "A la venta"),
            Sucursal.class, Map.of("nombre", "Nombre", "ubicacion", "Ubicación", "telefono", "Teléfono", "capacidad", "Capacidad",
                    "horarioApertura", "Abre", "horarioCierre", "Cierra", "diasAtencion", "Días", "estado", "Estado", "principal", "Principal"),
            CuentaBancaria.class, Map.of("banco", "Banco", "tipoCuenta", "Tipo", "numeroCuenta", "Número", "titular", "Titular",
                    "moneda", "Moneda", "enlacePago", "Enlace de pago", "activa", "Activa"),
            MembresiaSocio.class, Map.of("estado", "Membresía", "fechaVencimiento", "Vence"),
            Pago.class, Map.of("estado", "Cobro", "anuladoMotivo", "Motivo"),
            VentaProducto.class, Map.of("estado", "Venta", "anuladaMotivo", "Motivo"));

    private final EntityManagerFactory fabrica;

    @PostConstruct
    void registrar() {
        EventListenerRegistry registro = fabrica.unwrap(SessionFactoryImplementor.class).getServiceRegistry()
                .requireService(EventListenerRegistry.class);
        registro.appendListeners(EventType.POST_UPDATE, this);
        registro.appendListeners(EventType.POST_INSERT, this);
        registro.appendListeners(EventType.POST_DELETE, this);
    }

    @Override
    public void onPostUpdate(PostUpdateEvent evento) {
        CambiosDePeticion peticion = CambiosDePeticion.actual();
        if (peticion == null) {
            return;
        }
        Object quien = evento.getEntity();
        nombrar(peticion, quien);
        Object[] antes = evento.getOldState();
        if (antes == null) {
            return;
        }
        Object[] ahora = evento.getState();
        String[] propiedades = evento.getPersister().getPropertyNames();
        Map<String, String> campos = CAMPOS.get(Hibernate.getClass(quien));
        if (campos == null) {
            return;
        }
        for (int i = 0; i < propiedades.length; i++) {
            String campo = campos.get(propiedades[i]);
            if (campo != null) {
                String viejo = texto(antes[i]);
                String nuevo = texto(ahora[i]);
                if (!Objects.equals(viejo, nuevo)) {
                    peticion.agregar(campo, viejo, nuevo);
                }
            }
        }
    }

    @Override
    public void onPostInsert(PostInsertEvent evento) {
        CambiosDePeticion peticion = CambiosDePeticion.actual();
        if (peticion != null) {
            nombrar(peticion, evento.getEntity());
        }
    }

    @Override
    public void onPostDelete(PostDeleteEvent evento) {
        CambiosDePeticion peticion = CambiosDePeticion.actual();
        if (peticion != null) {
            nombrar(peticion, evento.getEntity());
        }
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }

    private static void nombrar(CambiosDePeticion peticion, Object que) {
        String nombre = nombre(que);
        if (nombre != null) {
            peticion.sobreSiFalta(nombre);
        }
    }

    private static String nombre(Object que) {
        // Lo que se puede nombrar sin volver a la base: en medio de un guardado no se puede consultar.
        if (que instanceof Socio s) {
            return s.getNombres() + " " + s.getApellidos();
        }
        if (que instanceof Personal p) {
            return p.getNombres() + " " + p.getApellidos();
        }
        if (que instanceof Pago p) {
            return p.getNumeroFactura() + deSocio(p.getSocio());
        }
        if (que instanceof VentaProducto v) {
            return v.getNumeroFactura();
        }
        if (que instanceof MovimientoFinanciero m) {
            return m.getConcepto();
        }
        if (que instanceof TipoMembresia t) {
            return t.getNombre();
        }
        if (que instanceof ProductoInventario p) {
            return p.getNombre();
        }
        if (que instanceof Sucursal s) {
            return s.getNombre();
        }
        if (que instanceof CuentaBancaria c) {
            return c.getBanco();
        }
        if (que instanceof Rutina r) {
            return r.getNombre();
        }
        if (que instanceof RecompensaRacha r) {
            return r.getTitulo();
        }
        if (que instanceof Ejercicio e) {
            return e.getNombre();
        }
        if (que instanceof GrupoMuscular g) {
            return g.getNombre();
        }
        return null;
    }

    private static String deSocio(Socio socio) {
        return socio != null && Hibernate.isInitialized(socio) ? " de " + nombre(Hibernate.unproxy(socio)) : "";
    }

    private String texto(Object valor) {
        if (valor == null || !Hibernate.isInitialized(valor)) {
            return null;
        }
        Object real = Hibernate.unproxy(valor);
        if (real instanceof Rol r) {
            return r.getNombre().replace("ROLE_", "").toLowerCase(Locale.ROOT);
        }
        if (real instanceof Boolean b) {
            return b ? "Sí" : "No";
        }
        if (real instanceof BigDecimal b) {
            return b.setScale(Math.max(b.scale(), 2)).toPlainString();
        }
        String nombre = nombre(real);
        return nombre != null ? nombre : real.toString();
    }
}
