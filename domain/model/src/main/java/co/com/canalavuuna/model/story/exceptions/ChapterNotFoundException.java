package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class ChapterNotFoundException extends BusinessException {

    public ChapterNotFoundException() {
        super(MessagesEnum.CHAPTER_NOT_FOUND.getMessage(), MessagesEnum.CHAPTER_NOT_FOUND.getOperationCode(),
                MessagesEnum.CHAPTER_NOT_FOUND.getCode());
    }
}
