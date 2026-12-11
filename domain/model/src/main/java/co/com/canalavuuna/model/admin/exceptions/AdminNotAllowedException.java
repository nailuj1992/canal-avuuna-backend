package co.com.canalavuuna.model.admin.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class AdminNotAllowedException extends BusinessException {

    public AdminNotAllowedException() {
        super(MessagesEnum.ADMIN_NOT_ALLOWED.getMessage(), MessagesEnum.ADMIN_NOT_ALLOWED.getOperationCode(),
                MessagesEnum.ADMIN_NOT_ALLOWED.getCode());
    }
}
