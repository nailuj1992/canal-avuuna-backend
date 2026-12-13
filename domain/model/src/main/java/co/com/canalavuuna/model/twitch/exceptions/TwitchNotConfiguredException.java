package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Falta la aplicacion de Twitch (TWITCH_CLIENT_ID y TWITCH_CLIENT_SECRET). */
public class TwitchNotConfiguredException extends BusinessException {

    public TwitchNotConfiguredException() {
        super(MessagesEnum.TWITCH_NOT_CONFIGURED.getMessage(), MessagesEnum.TWITCH_NOT_CONFIGURED.getOperationCode(),
                MessagesEnum.TWITCH_NOT_CONFIGURED.getCode());
    }
}
