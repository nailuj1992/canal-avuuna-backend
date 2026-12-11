package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class ChapterVersionConflictException extends BusinessException {

    public ChapterVersionConflictException() {
        super(MessagesEnum.CHAPTER_VERSION_CONFLICT.getMessage(), MessagesEnum.CHAPTER_VERSION_CONFLICT.getOperationCode(),
                MessagesEnum.CHAPTER_VERSION_CONFLICT.getCode());
    }
}
