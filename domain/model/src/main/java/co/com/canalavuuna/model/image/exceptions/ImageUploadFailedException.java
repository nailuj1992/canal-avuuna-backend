package co.com.canalavuuna.model.image.exceptions;

import co.com.canalavuuna.model.exception.TechnicalException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** El almacenamiento rechazo o no respondio. {@code detail} va al log: nunca debe incluir la clave. */
public class ImageUploadFailedException extends TechnicalException {

    public ImageUploadFailedException(String detail, Throwable cause) {
        super(MessagesEnum.IMAGE_UPLOAD_FAILED.getMessage(), MessagesEnum.IMAGE_UPLOAD_FAILED.getOperationCode(),
                MessagesEnum.IMAGE_UPLOAD_FAILED.getCode(), cause, detail);
    }
}
