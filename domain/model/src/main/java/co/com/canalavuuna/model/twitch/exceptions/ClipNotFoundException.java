package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** No existe ese clip. */
public class ClipNotFoundException extends BusinessException {

    public ClipNotFoundException() {
        super(MessagesEnum.CLIP_NOT_FOUND.getMessage(), MessagesEnum.CLIP_NOT_FOUND.getOperationCode(), MessagesEnum.CLIP_NOT_FOUND.getCode());
    }
}
