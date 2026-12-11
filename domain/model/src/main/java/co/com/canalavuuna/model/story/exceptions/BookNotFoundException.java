package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class BookNotFoundException extends BusinessException {

    public BookNotFoundException() {
        super(MessagesEnum.BOOK_NOT_FOUND.getMessage(), MessagesEnum.BOOK_NOT_FOUND.getOperationCode(),
                MessagesEnum.BOOK_NOT_FOUND.getCode());
    }
}
