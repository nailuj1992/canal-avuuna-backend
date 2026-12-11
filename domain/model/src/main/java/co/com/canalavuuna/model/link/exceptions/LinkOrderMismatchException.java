package co.com.canalavuuna.model.link.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class LinkOrderMismatchException extends BusinessException {

    public LinkOrderMismatchException() {
        super(MessagesEnum.LINK_ORDER_MISMATCH.getMessage(), MessagesEnum.LINK_ORDER_MISMATCH.getOperationCode(),
                MessagesEnum.LINK_ORDER_MISMATCH.getCode());
    }
}
