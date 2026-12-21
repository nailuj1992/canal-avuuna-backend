package co.com.canalavuuna.model.adaptation.exceptions;

import co.com.canalavuuna.model.exception.TechnicalException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/**
 * Fallo del proveedor de IA. {@code retryable}: se puede reintentar (limite de peticiones, error 5xx, tiempo agotado,
 * respuesta mal formada). El mensaje nunca incluye la clave ni el texto enviado.
 */
public class AiProviderException extends TechnicalException {

    private final boolean retryable;

    public AiProviderException(String message, boolean retryable) {
        super(message, MessagesEnum.ADAPTATION_PROVIDER_FAILED.getOperationCode(),
                MessagesEnum.ADAPTATION_PROVIDER_FAILED.getCode());
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
