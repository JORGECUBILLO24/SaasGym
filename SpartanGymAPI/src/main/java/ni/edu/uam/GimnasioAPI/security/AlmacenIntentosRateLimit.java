package ni.edu.uam.GimnasioAPI.security;

public interface AlmacenIntentosRateLimit {
    void registrar(String claveHash, LimitadorIntentos.Regla regla);

    void verificar(String claveHash, LimitadorIntentos.Regla regla);

    void reiniciar(String claveHash);

    void limpiarAntiguos();
}
