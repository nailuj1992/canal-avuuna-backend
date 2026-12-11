package co.com.canalavuuna.model.backup.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class BackupNotFoundException extends BusinessException {

    public BackupNotFoundException() {
        super(MessagesEnum.BACKUP_NOT_FOUND.getMessage(), MessagesEnum.BACKUP_NOT_FOUND.getOperationCode(), MessagesEnum.BACKUP_NOT_FOUND.getCode());
    }
}
