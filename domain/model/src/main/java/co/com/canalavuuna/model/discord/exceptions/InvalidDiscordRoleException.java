package co.com.canalavuuna.model.discord.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** El rol no es un id numerico de Discord. */
public class InvalidDiscordRoleException extends BusinessException {

    public InvalidDiscordRoleException() {
        super(MessagesEnum.DISCORD_INVALID_ROLE.getMessage(), MessagesEnum.DISCORD_INVALID_ROLE.getOperationCode(),
                MessagesEnum.DISCORD_INVALID_ROLE.getCode());
    }
}
