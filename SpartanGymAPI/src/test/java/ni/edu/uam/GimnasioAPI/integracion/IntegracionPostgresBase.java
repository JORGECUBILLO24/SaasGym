package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

/**
 * Base de las pruebas de integración contra un PostgreSQL REAL (concurrencia, bloqueos,
 * restricciones de la base). Con mocks no se puede probar una carrera: lo que importa es cómo
 * se comportan las transacciones y los bloqueos de la base de datos.
 *
 * Solo corren si SAASGYM_IT_DB_URL está definida: cada subclase debe declarar también
 * @EnabledIfEnvironmentVariable, porque JUnit no hereda esa condición de esta clase base. La CI la define con un servicio postgres:16.
 * En local, apuntarla a una base DESCARTABLE con el esquema ya cargado, nunca a una de verdad:
 *
 *   SAASGYM_IT_DB_URL=jdbc:postgresql://localhost:5432/saasgym_it
 *   SAASGYM_IT_DB_USER=postgres  SAASGYM_IT_DB_PASSWORD=...
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
public abstract class IntegracionPostgresBase {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtService jwtService;
    protected UUID gimnasioPruebasId;

    /** Una cuenta sembrada en la base, con el encabezado Authorization que le daría el login. */
    protected record Cuenta(UUID id, String correo, String token) {}

    protected Cuenta crearCuenta(UUID gimnasioId, String rolNombre) {
        return crearCuenta(gimnasioId, rolNombre, "hash");
    }

    protected Cuenta crearCuenta(UUID gimnasioId, String rolNombre, String passwordHash) {
        UUID id = UUID.randomUUID();
        String correo = "cuenta-" + id + "@integracion.test";
        int rolId = jdbcTemplate.queryForObject("SELECT id FROM roles WHERE nombre = ?", Integer.class, rolNombre);
        jdbcTemplate.update("""
                INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo)
                VALUES (?, ?, ?, ?, ?, TRUE)
                """, id, gimnasioId, correo, passwordHash, rolId);
        Rol rol = new Rol();
        rol.setId(rolId);
        rol.setNombre(rolNombre);
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setGimnasioId(gimnasioId);
        usuario.setEmail(correo);
        usuario.setPasswordHash(passwordHash);
        usuario.setRol(rol);
        return new Cuenta(id, correo, "Bearer " + jwtService.generateToken(new UserDetailsImpl(usuario)));
    }

    /** Sesión de quien administra la plataforma: no pertenece a ningún gimnasio. */
    protected String tokenPlataforma() {
        return crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN").token();
    }

    protected UUID crearGimnasio() {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, ?, 'c@integracion.test', ?)",
                id, "Gym " + id, "gym-" + id);
        return id;
    }

    @BeforeEach
    void establecerGimnasioDePrueba() {
        gimnasioPruebasId = jdbcTemplate.queryForObject(
                "SELECT id FROM gimnasios WHERE slug = 'spartan-gym'",
                UUID.class
        );
        TenantContext.setTenant(gimnasioPruebasId);
    }

    /** El gimnasio con que nace la base trae USD en su configuración: quien compare montos fija la suya. */
    protected void cobrarEnCordobas() {
        jdbcTemplate.update("UPDATE gimnasios SET moneda = 'NIO' WHERE id = ?", gimnasioPruebasId);
    }

    @AfterEach
    void limpiarContextoDeGimnasio() {
        TenantContext.clear();
    }

    @DynamicPropertySource
    static void baseDeDatos(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", () -> System.getenv("SAASGYM_IT_DB_URL"));
        // La base de integración se arma con las mismas migraciones que producción.
        registro.add("spring.flyway.enabled", () -> "true");
        registro.add("spring.datasource.username", () -> System.getenv().getOrDefault("SAASGYM_IT_DB_USER", "postgres"));
        registro.add("spring.datasource.password", () -> System.getenv().getOrDefault("SAASGYM_IT_DB_PASSWORD", "postgres"));
    }
}
