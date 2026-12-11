package co.com.canalavuuna.model.link.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Datos del enlace no validos. El detalle (que campo) va en {@code details}; el mensaje es el del catalogo. */
public class InvalidLinkException extends BusinessException {

    public InvalidLinkException(String detail) {
        super(MessagesEnum.LINK_INVALID.getMessage(), MessagesEnum.LINK_INVALID.getOperationCode(),
                MessagesEnum.LINK_INVALID.getCode(), detail);
    }
}
