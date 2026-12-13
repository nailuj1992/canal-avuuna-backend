package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** No existe un canal de Twitch con ese nombre. */
public class TwitchUserNotFoundException extends BusinessException {

    public TwitchUserNotFoundException() {
        super(MessagesEnum.TWITCH_USER_NOT_FOUND.getMessage(), MessagesEnum.TWITCH_USER_NOT_FOUND.getOperationCode(),
                MessagesEnum.TWITCH_USER_NOT_FOUND.getCode());
    }
}
