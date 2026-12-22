package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Crea la cuenta que administra la plataforma a partir del superadmin que hoy vive en un gimnasio, y
 * a este lo deja como administrador del suyo, con todo su historial.
 *
 * <p>Va al arrancar y no en una migración porque el correo sale de una variable: Flyway corre una
 * sola vez, y si ese día faltara la cuenta no se crearía nunca. Aquí se reintenta en cada arranque.
 *
 * <p>Pase lo que pase la API arranca, y mientras no haya cuenta de plataforma no se le quita el rol
 * a nadie. Los avisos no llevan el correo ni el hash. Por eso va en SQL directo: Hibernate escribiría
 * por su cuenta el error de PostgreSQL, que incluye el correo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CuentaPlataformaInicial implements ApplicationRunner {

    public enum Resultado {
        YA_EXISTIA, CREADA, FALTA_VARIABLE, CORREO_NO_VALIDO, CORREO_EN_USO, SIN_SUPERADMIN, VARIOS_SUPERADMINS, INACTIVA, ERROR
    }

    private static final String NO_SE_CREO = "La cuenta de plataforma no se creó: ";

    private final JdbcTemplate jdbcTemplate;
    private final TenantLookupService tenantLookupService;
    private final PlatformTransactionManager transactionManager;

    @Value("${app.plataforma.admin-email:}")
    private String correoConfigurado;

    @Value("${app.plataforma.revisar-al-arrancar:true}")
    private boolean revisarAlArrancar;

    @Override
    public void run(ApplicationArguments args) {
        if (revisarAlArrancar) {
            asegurar(correoConfigurado);
        }
    }

    /** Todo o nada. Se puede llamar las veces que haga falta: con la cuenta creada ya no cambia nada. */
    public Resultado asegurar(String correo) {
        try {
            Resultado resultado = new TransactionTemplate(transactionManager).execute(estado -> revisar(correo));
            avisar(resultado);
            return resultado;
        } catch (RuntimeException e) {
            // Solo la clase: el mensaje de PostgreSQL puede traer el correo.
            log.error(NO_SE_CREO + "falló la base de datos ({}). No se cambió nada; se reintenta en el próximo arranque.",
                    e.getClass().getSimpleName());
            return Resultado.ERROR;
        }
    }

    private Resultado revisar(String correo) {
        // Si arrancan dos instancias a la vez, la segunda espera aquí y encuentra la cuenta creada.
        jdbcTemplate.queryForObject("SELECT id FROM gimnasios WHERE id = ? FOR UPDATE", UUID.class, Gimnasio.PLATAFORMA_ID);

        List<Boolean> dePlataforma = jdbcTemplate.queryForList("""
                SELECT COALESCE(u.activo, FALSE) FROM usuarios u JOIN roles r ON r.id = u.rol_id
                 WHERE u.gimnasio_id = ? AND r.nombre = 'ROLE_SUPERADMIN'
                """, Boolean.class, Gimnasio.PLATAFORMA_ID);
        if (dePlataforma.contains(true)) {
            pasarSuperadminsDeGimnasioAAdmin();
            return Resultado.YA_EXISTIA;
        }
        if (!dePlataforma.isEmpty()) {
            return Resultado.INACTIVA;
        }

        if (correo == null || correo.isBlank()) {
            return Resultado.FALTA_VARIABLE;
        }
        String correoPlataforma;
        try {
            correoPlataforma = ValidacionCuenta.email(correo);
        } catch (ReglaNegocioException e) {
            return Resultado.CORREO_NO_VALIDO;
        }
        if (tenantLookupService.correoUsuarioEnUso(correoPlataforma)) {
            return Resultado.CORREO_EN_USO;
        }

        List<UUID> superadmins = jdbcTemplate.queryForList("""
                SELECT u.id FROM usuarios u JOIN roles r ON r.id = u.rol_id
                 WHERE u.gimnasio_id <> ? AND r.nombre = 'ROLE_SUPERADMIN' AND u.activo
                """, UUID.class, Gimnasio.PLATAFORMA_ID);
        if (superadmins.isEmpty()) {
            return Resultado.SIN_SUPERADMIN;
        }
        if (superadmins.size() > 1) {
            return Resultado.VARIOS_SUPERADMINS;
        }

        // La misma contraseña de hoy, para poder entrar; se cambia en el primer inicio de sesión.
        jdbcTemplate.update("""
                INSERT INTO usuarios (gimnasio_id, email, password_hash, rol_id, activo, debe_cambiar_password, correo_verificado)
                SELECT ?, ?, password_hash, rol_id, TRUE, TRUE, TRUE FROM usuarios WHERE id = ?
                """, Gimnasio.PLATAFORMA_ID, correoPlataforma, superadmins.get(0));
        pasarSuperadminsDeGimnasioAAdmin();
        return Resultado.CREADA;
    }

    /** Conservan correo, contraseña e historial. Sus sesiones se cierran: el token dice el rol viejo. */
    private void pasarSuperadminsDeGimnasioAAdmin() {
        jdbcTemplate.update("""
                INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos)
                SELECT u.id, u.gimnasio_id, 'Administrador', 'General'
                  FROM usuarios u JOIN roles r ON r.id = u.rol_id
                 WHERE u.gimnasio_id <> ? AND r.nombre = 'ROLE_SUPERADMIN'
                   AND NOT EXISTS (SELECT 1 FROM personal p WHERE p.usuario_id = u.id)
                """, Gimnasio.PLATAFORMA_ID);
        int pasados = jdbcTemplate.update("""
                UPDATE usuarios
                   SET rol_id = (SELECT id FROM roles WHERE nombre = 'ROLE_ADMIN'), auth_version = auth_version + 1
                 WHERE gimnasio_id <> ? AND rol_id = (SELECT id FROM roles WHERE nombre = 'ROLE_SUPERADMIN')
                """, Gimnasio.PLATAFORMA_ID);
        if (pasados > 0) {
            log.info("Cuentas de superadmin que pasan a administrador de su gimnasio: {}. Deben volver a iniciar sesión.", pasados);
        }
    }

    private static void avisar(Resultado resultado) {
        switch (resultado) {
            case YA_EXISTIA -> { }
            case CREADA -> log.info("Cuenta de plataforma creada. Entra por /plataforma/acceso con el correo de "
                    + "PLATAFORMA_ADMIN_EMAIL y la contraseña que ya usaba el superadmin; pedirá cambiarla.");
            case FALTA_VARIABLE -> log.warn(NO_SE_CREO + "falta la variable PLATAFORMA_ADMIN_EMAIL.");
            case CORREO_NO_VALIDO -> log.warn(NO_SE_CREO + "PLATAFORMA_ADMIN_EMAIL no es un correo válido.");
            case CORREO_EN_USO -> log.warn(NO_SE_CREO + "el correo de PLATAFORMA_ADMIN_EMAIL ya lo usa otra cuenta. Pon uno distinto.");
            case SIN_SUPERADMIN -> log.warn(NO_SE_CREO + "no hay ningún superadmin activo del que partir. "
                    + "Cómo crear el primero: docs/DEVELOPMENT.md.");
            case VARIOS_SUPERADMINS -> log.warn(NO_SE_CREO + "hay varios superadmins activos y no se sabe de cuál partir. Deja solo uno.");
            case INACTIVA -> log.warn("La cuenta de plataforma existe pero está inactiva: nadie puede administrar los gimnasios. "
                    + "Cómo recuperarla: docs/DEVELOPMENT.md.");
            case ERROR -> { }
        }
    }
}
