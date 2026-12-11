package co.com.canalavuuna.model.youtube.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class SyncTooSoonException extends BusinessException {

    public SyncTooSoonException() {
        super(MessagesEnum.YOUTUBE_SYNC_TOO_SOON.getMessage(), MessagesEnum.YOUTUBE_SYNC_TOO_SOON.getOperationCode(),
                MessagesEnum.YOUTUBE_SYNC_TOO_SOON.getCode());
    }
}
