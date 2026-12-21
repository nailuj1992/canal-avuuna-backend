package co.com.canalavuuna.model.adaptation;

/** Respuesta de un proveedor de IA: el texto (JSON) y el consumo que informa el proveedor. */
public record AiCompletion(String text, int inputTokens, int outputTokens, String model) {
}
