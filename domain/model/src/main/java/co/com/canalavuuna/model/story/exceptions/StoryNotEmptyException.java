package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class StoryNotEmptyException extends BusinessException {

    public StoryNotEmptyException() {
        super(MessagesEnum.STORY_NOT_EMPTY.getMessage(), MessagesEnum.STORY_NOT_EMPTY.getOperationCode(),
                MessagesEnum.STORY_NOT_EMPTY.getCode());
    }
}
