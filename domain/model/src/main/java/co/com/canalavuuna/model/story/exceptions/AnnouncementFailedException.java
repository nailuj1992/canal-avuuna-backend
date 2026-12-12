package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.TechnicalException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** El destino de los anuncios rechazo o no respondio. {@code detail} va al log: nunca debe incluir la URL secreta. */
public class AnnouncementFailedException extends TechnicalException {

    public AnnouncementFailedException(String detail, Throwable cause) {
        super(MessagesEnum.ANNOUNCEMENT_FAILED.getMessage(), MessagesEnum.ANNOUNCEMENT_FAILED.getOperationCode(),
                MessagesEnum.ANNOUNCEMENT_FAILED.getCode(), cause, detail);
    }
}
