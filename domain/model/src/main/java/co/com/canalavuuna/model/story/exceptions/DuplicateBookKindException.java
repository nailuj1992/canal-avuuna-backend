package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class DuplicateBookKindException extends BusinessException {

    public DuplicateBookKindException() {
        super(MessagesEnum.DUPLICATE_BOOK_KIND.getMessage(), MessagesEnum.DUPLICATE_BOOK_KIND.getOperationCode(),
                MessagesEnum.DUPLICATE_BOOK_KIND.getCode());
    }
}
