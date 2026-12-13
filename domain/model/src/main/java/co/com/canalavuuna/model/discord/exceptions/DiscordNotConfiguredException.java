package co.com.canalavuuna.model.discord.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Falta la aplicacion de Discord (DISCORD_CLIENT_ID y DISCORD_CLIENT_SECRET). */
public class DiscordNotConfiguredException extends BusinessException {

    public DiscordNotConfiguredException() {
        super(MessagesEnum.DISCORD_NOT_CONFIGURED.getMessage(), MessagesEnum.DISCORD_NOT_CONFIGURED.getOperationCode(),
                MessagesEnum.DISCORD_NOT_CONFIGURED.getCode());
    }
}
