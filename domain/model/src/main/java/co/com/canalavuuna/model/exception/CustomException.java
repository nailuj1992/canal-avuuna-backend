package co.com.canalavuuna.model.exception;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public abstract class CustomException extends RuntimeException {

    private final List<Error> errors = new ArrayList<>();
    private final int clientCode;
    private final String opcode;

    protected CustomException(String message, String code, int clientCode, Throwable throwable, String... details) {
        super(message, throwable);
        errors.add(new Error(code, message, LocalDateTime.now(), List.of(details)));
        this.clientCode = clientCode;
        this.opcode = code;
    }

    protected CustomException(String message, String code, int clientCode) {
        this(message, code, clientCode, null);
    }

    public List<Error> getErrors() {
        return errors;
    }

    public int getClientCode() {
        return clientCode;
    }

    public String getOpcode() {
        return opcode;
    }
}
