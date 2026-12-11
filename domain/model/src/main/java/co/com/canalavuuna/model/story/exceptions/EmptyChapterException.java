package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class EmptyChapterException extends BusinessException {

    public EmptyChapterException() {
        super(MessagesEnum.CHAPTER_EMPTY.getMessage(), MessagesEnum.CHAPTER_EMPTY.getOperationCode(),
                MessagesEnum.CHAPTER_EMPTY.getCode());
    }
}
