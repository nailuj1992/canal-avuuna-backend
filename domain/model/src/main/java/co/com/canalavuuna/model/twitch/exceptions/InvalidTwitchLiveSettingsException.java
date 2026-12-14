package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** La espera antes de anunciar un directo esta fuera de rango. */
public class InvalidTwitchLiveSettingsException extends BusinessException {

    public InvalidTwitchLiveSettingsException() {
        super(MessagesEnum.TWITCH_INVALID_SETTINGS.getMessage(),
                MessagesEnum.TWITCH_INVALID_SETTINGS.getOperationCode(),
                MessagesEnum.TWITCH_INVALID_SETTINGS.getCode());
    }
}
