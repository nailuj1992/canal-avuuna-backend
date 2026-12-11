package co.com.canalavuuna.model.story.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class ScheduleInPastException extends BusinessException {

    public ScheduleInPastException() {
        super(MessagesEnum.SCHEDULE_IN_PAST.getMessage(), MessagesEnum.SCHEDULE_IN_PAST.getOperationCode(),
                MessagesEnum.SCHEDULE_IN_PAST.getCode());
    }
}
