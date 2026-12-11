package co.com.canalavuuna.model.image.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class ImageTooLargeException extends BusinessException {

    public ImageTooLargeException() {
        super(MessagesEnum.IMAGE_TOO_LARGE.getMessage(), MessagesEnum.IMAGE_TOO_LARGE.getOperationCode(),
                MessagesEnum.IMAGE_TOO_LARGE.getCode());
    }
}
