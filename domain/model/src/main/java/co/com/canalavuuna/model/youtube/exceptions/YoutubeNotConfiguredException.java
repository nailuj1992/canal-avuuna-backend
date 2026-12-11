package co.com.canalavuuna.model.youtube.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class YoutubeNotConfiguredException extends BusinessException {

    public YoutubeNotConfiguredException() {
        super(MessagesEnum.YOUTUBE_NOT_CONFIGURED.getMessage(), MessagesEnum.YOUTUBE_NOT_CONFIGURED.getOperationCode(),
                MessagesEnum.YOUTUBE_NOT_CONFIGURED.getCode());
    }
}
