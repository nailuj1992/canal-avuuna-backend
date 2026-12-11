package co.com.canalavuuna.model.backup.exceptions;

import co.com.canalavuuna.model.exception.TechnicalException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** El almacenamiento rechazo o no respondio. {@code detail} va al log: nunca debe incluir la clave. */
public class BackupFailedException extends TechnicalException {

    public BackupFailedException(String detail, Throwable cause) {
        super(MessagesEnum.BACKUP_FAILED.getMessage(), MessagesEnum.BACKUP_FAILED.getOperationCode(),
                MessagesEnum.BACKUP_FAILED.getCode(), cause, detail);
    }
}
