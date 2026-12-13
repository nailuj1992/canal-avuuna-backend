package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** El nombre del canal de Twitch no es valido. */
public class InvalidTwitchLoginException extends BusinessException {

    public InvalidTwitchLoginException() {
        super(MessagesEnum.TWITCH_INVALID_LOGIN.getMessage(), MessagesEnum.TWITCH_INVALID_LOGIN.getOperationCode(),
                MessagesEnum.TWITCH_INVALID_LOGIN.getCode());
    }
}
