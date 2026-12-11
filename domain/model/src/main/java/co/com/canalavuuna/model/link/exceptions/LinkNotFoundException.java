package co.com.canalavuuna.model.link.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class LinkNotFoundException extends BusinessException {

    public LinkNotFoundException() {
        super(MessagesEnum.LINK_NOT_FOUND.getMessage(), MessagesEnum.LINK_NOT_FOUND.getOperationCode(),
                MessagesEnum.LINK_NOT_FOUND.getCode());
    }
}
