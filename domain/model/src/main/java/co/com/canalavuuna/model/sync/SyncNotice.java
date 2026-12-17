package co.com.canalavuuna.model.sync;

/**
 * Un aviso de la sincronizacion. {@code code} es estable (el panel lo traduce); {@code detail} da el dato concreto
 * (p. ej. el texto de un titulo o una cantidad) y {@code seq} el bloque del documento, si aplica.
 */
public record SyncNotice(String code, NoticeLevel level, String detail, Integer seq) {

    public static SyncNotice info(String code, String detail) {
        return new SyncNotice(code, NoticeLevel.INFO, detail, null);
    }

    public static SyncNotice warning(String code, String detail) {
        return new SyncNotice(code, NoticeLevel.WARNING, detail, null);
    }

    public static SyncNotice warning(String code, String detail, Integer seq) {
        return new SyncNotice(code, NoticeLevel.WARNING, detail, seq);
    }

    public static SyncNotice error(String code, String detail) {
        return new SyncNotice(code, NoticeLevel.ERROR, detail, null);
    }

    public static SyncNotice error(String code, String detail, Integer seq) {
        return new SyncNotice(code, NoticeLevel.ERROR, detail, seq);
    }
}
