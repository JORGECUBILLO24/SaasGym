package ni.edu.uam.GimnasioAPI.security;

import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;
import java.util.function.Supplier;

public final class TenantContext {

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static void setTenant(UUID gimnasioId) {
        if (gimnasioId == null) {
            throw new IllegalArgumentException("El gimnasio activo es obligatorio.");
        }
        CURRENT.set(gimnasioId);
    }

    /**
     * Hace algo dentro de otro gimnasio y vuelve al de antes, también si falla.
     *
     * <p>Se llama antes de abrir la transacción: la sesión de Hibernate se queda con el gimnasio con
     * el que se abrió, así que cambiarlo a mitad de una no tendría efecto y se tocarían los datos
     * del gimnasio equivocado.
     */
    public static <T> T ejecutarEn(UUID gimnasioId, Supplier<T> accion) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("No se puede cambiar de gimnasio dentro de una transacción.");
        }
        UUID anterior = CURRENT.get();
        setTenant(gimnasioId);
        try {
            return accion.get();
        } finally {
            if (anterior == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(anterior);
            }
        }
    }

    public static UUID requireTenantId() {
        UUID gimnasioId = CURRENT.get();
        if (gimnasioId == null) {
            throw new IllegalStateException("No se resolvió el gimnasio para esta solicitud.");
        }
        return gimnasioId;
    }

    /**
     * El gimnasio de esta solicitud, o el UUID cero si no hay sesión (no coincide con ningún gimnasio).
     * Sirve para las consultas que nombran su gimnasio, como las de SQL directo.
     */
    public static UUID gimnasioActual() {
        return tenantIdForHibernate();
    }

    static UUID tenantIdForHibernate() {
        UUID gimnasioId = CURRENT.get();
        return gimnasioId == null ? new UUID(0L, 0L) : gimnasioId;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
