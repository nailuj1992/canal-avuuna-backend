package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.TechnicalException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Twitch rechazo o no respondio. {@code detail} va al log: nunca incluye el secreto de la aplicacion ni tokens. */
public class TwitchRequestFailedException extends TechnicalException {

    private final String detail;

    public TwitchRequestFailedException(String detail) {
        super(MessagesEnum.TWITCH_REQUEST_FAILED.getMessage(), MessagesEnum.TWITCH_REQUEST_FAILED.getOperationCode(),
                MessagesEnum.TWITCH_REQUEST_FAILED.getCode(), null, detail);
        this.detail = detail;
    }

    public String getDetail() {
        return detail;
    }
}
