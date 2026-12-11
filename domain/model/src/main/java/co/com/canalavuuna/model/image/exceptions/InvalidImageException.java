package co.com.canalavuuna.model.image.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class InvalidImageException extends BusinessException {

    public InvalidImageException() {
        super(MessagesEnum.IMAGE_INVALID.getMessage(), MessagesEnum.IMAGE_INVALID.getOperationCode(),
                MessagesEnum.IMAGE_INVALID.getCode());
    }
}
