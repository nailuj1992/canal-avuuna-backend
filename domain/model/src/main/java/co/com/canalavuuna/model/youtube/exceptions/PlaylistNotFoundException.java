package co.com.canalavuuna.model.youtube.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class PlaylistNotFoundException extends BusinessException {

    public PlaylistNotFoundException() {
        super(MessagesEnum.PLAYLIST_NOT_FOUND.getMessage(), MessagesEnum.PLAYLIST_NOT_FOUND.getOperationCode(),
                MessagesEnum.PLAYLIST_NOT_FOUND.getCode());
    }
}
