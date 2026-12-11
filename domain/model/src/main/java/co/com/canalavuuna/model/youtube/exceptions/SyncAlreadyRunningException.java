package co.com.canalavuuna.model.youtube.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class SyncAlreadyRunningException extends BusinessException {

    public SyncAlreadyRunningException() {
        super(MessagesEnum.YOUTUBE_SYNC_RUNNING.getMessage(), MessagesEnum.YOUTUBE_SYNC_RUNNING.getOperationCode(),
                MessagesEnum.YOUTUBE_SYNC_RUNNING.getCode());
    }
}
