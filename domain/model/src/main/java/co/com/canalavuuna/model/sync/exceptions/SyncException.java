package co.com.canalavuuna.model.sync.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Errores de la sincronizacion de documentos; {@code detail} explica cual (sin datos sensibles). */
public class SyncException extends BusinessException {

    private SyncException(MessagesEnum message, String detail) {
        super(message.getMessage(), message.getOperationCode(), message.getCode(), detail == null ? "" : detail);
    }

    public static SyncException invalidManuscript(String detail) {
        return new SyncException(MessagesEnum.SYNC_INVALID_MANUSCRIPT, detail);
    }

    public static SyncException invalidImage(String detail) {
        return new SyncException(MessagesEnum.SYNC_INVALID_IMAGE, detail);
    }

    public static SyncException invalidDecision(String detail) {
        return new SyncException(MessagesEnum.SYNC_INVALID_DECISION, detail);
    }

    public static SyncException notFound() {
        return new SyncException(MessagesEnum.SYNC_NOT_FOUND, null);
    }

    public static SyncException wrongStep(String detail) {
        return new SyncException(MessagesEnum.SYNC_WRONG_STEP, detail);
    }

    public static SyncException stale(String detail) {
        return new SyncException(MessagesEnum.SYNC_STALE, detail);
    }

    public static SyncException limitExceeded(String detail) {
        return new SyncException(MessagesEnum.SYNC_LIMIT_EXCEEDED, detail);
    }

    public static SyncException unresolved(String detail) {
        return new SyncException(MessagesEnum.SYNC_UNRESOLVED, detail);
    }

    public static SyncException tooManySessions() {
        return new SyncException(MessagesEnum.SYNC_TOO_MANY_SESSIONS, null);
    }
}
