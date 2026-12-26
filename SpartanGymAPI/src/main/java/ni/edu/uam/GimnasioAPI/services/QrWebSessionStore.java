package ni.edu.uam.GimnasioAPI.services;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Shared abstraction for temporary web QR sessions (not the attendance ledger). */
public interface QrWebSessionStore {
    /**
     * Guarda la sesion del QR que el socio escanea. {@code creador} es el id del usuario del personal que
     * lo genero, o la puerta que lo muestra: solo quien lo genero puede consultar despues quien lo escaneo.
     */
    void guardar(UUID sessionId, String tokenHash, Instant expira, String creador);

    /** Sesion sin creador conocido (pruebas y datos anteriores a este cambio). */
    default void guardar(UUID sessionId, String tokenHash, Instant expira) {
        guardar(sessionId, tokenHash, expira, null);
    }

    Optional<Session> buscar(UUID sessionId);

    record Session(String tokenHash, Instant expira, String creador) {
        public Session(String tokenHash, Instant expira) {
            this(tokenHash, expira, null);
        }

        private static final String PUERTA = "puerta:";

        /** El QR que muestra una puerta lo crea ella con su clave, no una persona. */
        public static String creadorPuerta(UUID clave) {
            return PUERTA + clave;
        }

        /** La puerta que lo muestra; vacío si lo creó una persona. */
        public Optional<UUID> puerta() {
            return creador == null || !creador.startsWith(PUERTA) ? Optional.empty()
                    : Optional.of(UUID.fromString(creador.substring(PUERTA.length())));
        }

        public boolean expirado() {
            return Instant.now().isAfter(expira);
        }
    }
}
