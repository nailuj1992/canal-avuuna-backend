package co.com.canalavuuna.model.exception;

public class TechnicalException extends CustomException {

    public TechnicalException(String message, String code, int clientCode, Throwable throwable, String... details) {
        super(message, code, clientCode, throwable, details);
    }

    public TechnicalException(String message, String code, int clientCode) {
        super(message, code, clientCode);
    }
}
