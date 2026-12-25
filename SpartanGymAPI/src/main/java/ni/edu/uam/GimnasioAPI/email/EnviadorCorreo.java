package ni.edu.uam.GimnasioAPI.email;

/**
 * Transporte de correo. Existe para que el envío no dependa de SMTP: Render free bloquea los
 * puertos SMTP (25/465/587), así que en la nube se usa la API HTTP de un proveedor sobre el 443.
 * El transporte se elige con MAIL_PROVIDER (ver {@link ConfiguracionCorreo}).
 */
public interface EnviadorCorreo {

    /** Nombre corto del transporte, solo para los logs. */
    String nombre();

    /** false cuando faltan credenciales o remitente: quien llama lo registra y no intenta enviar. */
    boolean estaConfigurado();

    /** Dirección desde la que salen los correos (MAIL_FROM). */
    String remitente();

    /**
     * true si el transporte puede incrustar el logo por CID. Si es false, el HTML tiene que usar
     * el encabezado de texto en vez de un src="cid:..." que no se resolvería.
     */
    boolean soportaLogoInline();

    /** Envía el correo. Lanza una excepción con el motivo si el transporte lo rechaza. */
    void enviar(CorreoSaliente correo) throws Exception;

    /**
     * Para los correos que no llevan códigos, enlaces de acceso ni contraseñas: si no sale, se guarda y se
     * reintenta más tarde.
     *
     * @return si salió ahora
     */
    default boolean enviarOGuardar(CorreoSaliente correo) throws Exception {
        enviar(correo);
        return true;
    }
}
