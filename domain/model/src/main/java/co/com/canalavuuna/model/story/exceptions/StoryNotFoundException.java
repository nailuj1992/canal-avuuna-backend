package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class StoryNotFoundException extends BusinessException {

    public StoryNotFoundException() {
        super(MessagesEnum.STORY_NOT_FOUND.getMessage(), MessagesEnum.STORY_NOT_FOUND.getOperationCode(),
                MessagesEnum.STORY_NOT_FOUND.getCode());
    }
}
