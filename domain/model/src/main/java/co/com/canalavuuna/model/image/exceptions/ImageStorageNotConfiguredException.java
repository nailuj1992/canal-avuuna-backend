package co.com.canalavuuna.model.image.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class ImageStorageNotConfiguredException extends BusinessException {

    public ImageStorageNotConfiguredException() {
        super(MessagesEnum.IMAGE_STORAGE_NOT_CONFIGURED.getMessage(), MessagesEnum.IMAGE_STORAGE_NOT_CONFIGURED.getOperationCode(),
                MessagesEnum.IMAGE_STORAGE_NOT_CONFIGURED.getCode());
    }
}
