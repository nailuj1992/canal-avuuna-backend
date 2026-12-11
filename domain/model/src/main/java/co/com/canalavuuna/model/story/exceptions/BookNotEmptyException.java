package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class BookNotEmptyException extends BusinessException {

    public BookNotEmptyException() {
        super(MessagesEnum.BOOK_NOT_EMPTY.getMessage(), MessagesEnum.BOOK_NOT_EMPTY.getOperationCode(),
                MessagesEnum.BOOK_NOT_EMPTY.getCode());
    }
}
