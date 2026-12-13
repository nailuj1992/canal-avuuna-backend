package co.com.canalavuuna.model.discord.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Plantilla vacia, demasiado larga, sin {enlace} o con una variable que ese tipo de mensaje no tiene. */
public class InvalidMessageTemplateException extends BusinessException {

    public InvalidMessageTemplateException() {
        super(MessagesEnum.DISCORD_INVALID_TEMPLATE.getMessage(),
                MessagesEnum.DISCORD_INVALID_TEMPLATE.getOperationCode(), MessagesEnum.DISCORD_INVALID_TEMPLATE.getCode());
    }
}
