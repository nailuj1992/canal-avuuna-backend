package co.com.canalavuuna.model.twitch.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Se sincronizo hace menos de un minuto. */
public class ClipSyncTooSoonException extends BusinessException {

    public ClipSyncTooSoonException() {
        super(MessagesEnum.CLIP_SYNC_TOO_SOON.getMessage(), MessagesEnum.CLIP_SYNC_TOO_SOON.getOperationCode(), MessagesEnum.CLIP_SYNC_TOO_SOON.getCode());
    }
}
