package co.com.canalavuuna.model.discord.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** No hay canal de Discord conectado. */
public class DiscordNotConnectedException extends BusinessException {

    public DiscordNotConnectedException() {
        super(MessagesEnum.DISCORD_NOT_CONNECTED.getMessage(), MessagesEnum.DISCORD_NOT_CONNECTED.getOperationCode(),
                MessagesEnum.DISCORD_NOT_CONNECTED.getCode());
    }
}
