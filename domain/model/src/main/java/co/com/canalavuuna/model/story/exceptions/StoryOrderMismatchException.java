package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class StoryOrderMismatchException extends BusinessException {

    public StoryOrderMismatchException() {
        super(MessagesEnum.STORY_ORDER_MISMATCH.getMessage(), MessagesEnum.STORY_ORDER_MISMATCH.getOperationCode(),
                MessagesEnum.STORY_ORDER_MISMATCH.getCode());
    }
}
