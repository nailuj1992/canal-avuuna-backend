package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class InvalidStoryException extends BusinessException {

    public InvalidStoryException(String detail) {
        super(MessagesEnum.STORY_INVALID.getMessage(), MessagesEnum.STORY_INVALID.getOperationCode(),
                MessagesEnum.STORY_INVALID.getCode(), detail);
    }
}
