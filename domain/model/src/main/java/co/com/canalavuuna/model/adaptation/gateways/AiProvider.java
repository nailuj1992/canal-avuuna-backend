package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.AiCompletion;
import co.com.canalavuuna.model.adaptation.AiPrompt;

/**
 * Proveedor de IA (OpenAI es el primero). La logica de adaptacion no depende de ninguno: cambiar de proveedor es
 * escribir otro adaptador. Las claves viven solo en el adaptador (back), nunca en el front ni en el repositorio.
 */
public interface AiProvider {

    /** Nombre corto del proveedor ("openai"), para el registro de cada generacion. */
    String name();

    /** Modelo configurado. */
    String model();

    boolean isConfigured();

    /**
     * Una llamada. Debe devolver un objeto JSON en {@link AiCompletion#text()}.
     *
     * @throws co.com.canalavuuna.model.adaptation.exceptions.AiProviderException si falla (y si se puede reintentar)
     */
    AiCompletion complete(AiPrompt prompt);
}
