package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** No hay canal de Twitch para los clips. */
public class TwitchChannelMissingException extends BusinessException {

    public TwitchChannelMissingException() {
        super(MessagesEnum.TWITCH_CHANNEL_MISSING.getMessage(), MessagesEnum.TWITCH_CHANNEL_MISSING.getOperationCode(), MessagesEnum.TWITCH_CHANNEL_MISSING.getCode());
    }
}
