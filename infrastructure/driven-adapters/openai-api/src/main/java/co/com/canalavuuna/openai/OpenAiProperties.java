package co.com.canalavuuna.openai;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * OpenAI para las adaptaciones ({@code app.adaptation.openai.*}). Sin clave, las adaptaciones con IA quedan
 * desactivadas (503 ADP-0503) y el resto del sitio funciona igual.
 *
 * @param apiKey  clave de la API (SECRETA: solo .env o Railway; nunca en el front, logs, mensajes ni repositorio)
 * @param model   modelo de Chat Completions (configurable: cambiarlo no requiere tocar el codigo)
 * @param timeout tiempo maximo por llamada (un bloque largo puede tardar minutos)
 */
@ConfigurationProperties(prefix = "app.adaptation.openai")
public record OpenAiProperties(String apiKey, String model, Duration timeout) {

    public static final String DEFAULT_MODEL = "gpt-4.1";

    public OpenAiProperties {
        apiKey = apiKey == null || apiKey.isBlank() ? null : apiKey.strip();
        model = model == null || model.isBlank() ? DEFAULT_MODEL : model.strip();
        timeout = timeout == null ? Duration.ofMinutes(5) : timeout;
    }

    public boolean configured() {
        return apiKey != null;
    }

    /** Sin la clave: este record puede acabar en un log de configuracion. */
    @Override
    public String toString() {
        return "OpenAiProperties[apiKey=" + (apiKey == null ? "unset" : "***") + ", model=" + model + ", timeout="
                + timeout + "]";
    }
}
