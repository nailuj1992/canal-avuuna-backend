package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Ya hay una sincronizacion de clips en curso. */
public class ClipSyncRunningException extends BusinessException {

    public ClipSyncRunningException() {
        super(MessagesEnum.CLIP_SYNC_RUNNING.getMessage(), MessagesEnum.CLIP_SYNC_RUNNING.getOperationCode(), MessagesEnum.CLIP_SYNC_RUNNING.getCode());
    }
}
