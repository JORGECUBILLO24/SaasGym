package ni.edu.uam.GimnasioAPI.security;

import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;
import java.util.function.Supplier;

public final class TenantContext {

    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static void setTenant(UUID gimnasioId) {
        if (gimnasioId == null) {
            throw new IllegalArgumentException("El gimnasio activo es obligatorio.");
        }
        CURRENT.set(new Context(gimnasioId, false));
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
        Context anterior = CURRENT.get();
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

    public static void allowRootAccess() {
        Context context = CURRENT.get();
        if (context == null) {
            throw new IllegalStateException("No se puede habilitar acceso raíz sin un gimnasio autenticado.");
        }
        CURRENT.set(new Context(context.gimnasioId(), true));
    }

    public static UUID requireTenantId() {
        Context context = CURRENT.get();
        if (context == null) {
            throw new IllegalStateException("No se resolvió el gimnasio para esta solicitud.");
        }
        return context.gimnasioId();
    }

    /**
     * El gimnasio de esta solicitud, o el UUID cero si no hay sesión (no coincide con ningún gimnasio).
     * Sirve para filtrar a mano cuando el acceso raíz del superadmin apaga el filtro de Hibernate.
     */
    public static UUID gimnasioActual() {
        return tenantIdForHibernate();
    }

    static UUID tenantIdForHibernate() {
        Context context = CURRENT.get();
        return context == null ? new UUID(0L, 0L) : context.gimnasioId();
    }

    public static boolean isRoot() {
        Context context = CURRENT.get();
        return context != null && context.root();
    }

    public static void clear() {
        CURRENT.remove();
    }

    private record Context(UUID gimnasioId, boolean root) {}
}
