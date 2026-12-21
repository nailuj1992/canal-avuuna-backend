package co.com.canalavuuna.model.adaptation;

/**
 * Peticion a un proveedor de IA: instrucciones de sistema, mensaje con el contenido (JSON) y tope de salida. La
 * respuesta esperada es un objeto JSON.
 */
public record AiPrompt(String system, String user, int maxOutputTokens) {
}
