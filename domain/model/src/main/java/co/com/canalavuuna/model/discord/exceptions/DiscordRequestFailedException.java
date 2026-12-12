package co.com.canalavuuna.model.discord.exceptions;

import co.com.canalavuuna.model.exception.TechnicalException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/**
 * Discord rechazo o no respondio. {@code detail} va al log y al panel (ultimo error): nunca debe incluir el token del
 * webhook ni el secreto de la aplicacion.
 */
public class DiscordRequestFailedException extends TechnicalException {

    private final String detail;

    public DiscordRequestFailedException(String detail, Throwable cause) {
        super(MessagesEnum.DISCORD_REQUEST_FAILED.getMessage(), MessagesEnum.DISCORD_REQUEST_FAILED.getOperationCode(),
                MessagesEnum.DISCORD_REQUEST_FAILED.getCode(), cause, detail);
        this.detail = detail;
    }

    public String getDetail() {
        return detail;
    }
}
