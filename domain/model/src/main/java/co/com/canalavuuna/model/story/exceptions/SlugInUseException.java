package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class SlugInUseException extends BusinessException {

    public SlugInUseException() {
        super(MessagesEnum.STORY_SLUG_IN_USE.getMessage(), MessagesEnum.STORY_SLUG_IN_USE.getOperationCode(),
                MessagesEnum.STORY_SLUG_IN_USE.getCode());
    }
}
