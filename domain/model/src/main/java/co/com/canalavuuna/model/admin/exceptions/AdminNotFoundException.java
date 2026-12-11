package co.com.canalavuuna.model.admin.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class AdminNotFoundException extends BusinessException {

    public AdminNotFoundException() {
        super(MessagesEnum.ADMIN_NOT_FOUND.getMessage(), MessagesEnum.ADMIN_NOT_FOUND.getOperationCode(),
                MessagesEnum.ADMIN_NOT_FOUND.getCode());
    }
}
