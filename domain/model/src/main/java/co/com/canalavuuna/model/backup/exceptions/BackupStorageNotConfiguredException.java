package co.com.canalavuuna.model.backup.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

public class BackupStorageNotConfiguredException extends BusinessException {

    public BackupStorageNotConfiguredException() {
        super(MessagesEnum.BACKUP_STORAGE_NOT_CONFIGURED.getMessage(), MessagesEnum.BACKUP_STORAGE_NOT_CONFIGURED.getOperationCode(), MessagesEnum.BACKUP_STORAGE_NOT_CONFIGURED.getCode());
    }
}
