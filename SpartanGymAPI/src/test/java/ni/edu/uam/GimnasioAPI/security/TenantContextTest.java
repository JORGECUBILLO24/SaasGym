package ni.edu.uam.GimnasioAPI.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantContextTest {

    private final UUID propio = UUID.randomUUID();
    private final UUID otro = UUID.randomUUID();

    @AfterEach
    void limpiar() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TenantContext.clear();
    }

    @Test
    void ejecutaEnElOtroGimnasioSinAccesoRaizYVuelveAlSuyo() {
        TenantContext.setTenant(propio);
        TenantContext.allowRootAccess();

        UUID usado = TenantContext.ejecutarEn(otro, () -> {
            assertThat(TenantContext.isRoot()).isFalse();
            return TenantContext.requireTenantId();
        });

        assertThat(usado).isEqualTo(otro);
        assertThat(TenantContext.requireTenantId()).isEqualTo(propio);
        assertThat(TenantContext.isRoot()).isTrue();
    }

    @Test
    void vuelveAlSuyoAunqueFalle() {
        TenantContext.setTenant(propio);

        assertThatThrownBy(() -> TenantContext.ejecutarEn(otro, () -> {
            throw new IllegalArgumentException("fallo");
        })).isInstanceOf(IllegalArgumentException.class);

        assertThat(TenantContext.requireTenantId()).isEqualTo(propio);
    }

    @Test
    void sinGimnasioAntesQuedaSinGimnasio() {
        TenantContext.ejecutarEn(otro, () -> null);

        assertThatThrownBy(TenantContext::requireTenantId).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void dentroDeUnaTransaccionSeNiega() {
        TransactionSynchronizationManager.setActualTransactionActive(true);

        assertThatThrownBy(() -> TenantContext.ejecutarEn(otro, () -> null)).isInstanceOf(IllegalStateException.class);
    }
}
