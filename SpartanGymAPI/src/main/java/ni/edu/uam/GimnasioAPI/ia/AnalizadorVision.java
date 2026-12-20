package ni.edu.uam.GimnasioAPI.ia;

import tools.jackson.databind.JsonNode;

/**
 * Modelo de IA con visión que responde en JSON. Igual que el correo (MAIL_PROVIDER), el
 * proveedor se cambia con variables y sin tocar código: ver {@link ConfiguracionIa}.
 */
public interface AnalizadorVision {

    /** Nombre corto del proveedor y modelo, solo para los logs. */
    String nombre();

    /** false cuando falta la clave o el proveedor está apagado: el servicio responde sin IA. */
    boolean estaConfigurado();

    /**
     * Pide un análisis y devuelve el objeto JSON que respondió el modelo.
     *
     * @param instrucciones reglas fijas del análisis (van como mensaje de sistema)
     * @param pedido        datos de esta consulta, en texto
     * @param imagen        foto opcional; puede ser null
     * @throws ni.edu.uam.GimnasioAPI.exceptions.ServicioIaNoDisponibleException si el proveedor no responde,
     *         rechaza el pedido o devuelve algo que no es JSON
     */
    JsonNode analizar(String instrucciones, String pedido, ImagenAnalisis imagen);
}
