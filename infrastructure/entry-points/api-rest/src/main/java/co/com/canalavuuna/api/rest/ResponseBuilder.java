package co.com.canalavuuna.api.rest;

import co.com.canalavuuna.model.exception.CustomException;
import co.com.canalavuuna.model.messages.MessagesEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.sql.SQLTransientConnectionException;

public final class ResponseBuilder {

    private static final Logger log = LoggerFactory.getLogger(ResponseBuilder.class);

    private final String code;
    private final String message;
    private final Object data;

    private ResponseBuilder(String code, String message, Object data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public Object getData() {
        return data;
    }

    public static ResponseEntity<ResponseBuilder> success(Object data, MessagesEnum messagesEnum) {
        ResponseBuilder body = new ResponseBuilder(
                messagesEnum.getOperationCode(),
                Messages.of(messagesEnum),
                data);
        return ResponseEntity.status(HttpStatus.valueOf(messagesEnum.getCode())).body(body);
    }

    public static ResponseEntity<ResponseBuilder> error(MessagesEnum messagesEnum) {
        return error(messagesEnum, Messages.of(messagesEnum));
    }

    public static ResponseEntity<ResponseBuilder> error(MessagesEnum messagesEnum, String customMessage) {
        ResponseBuilder body = new ResponseBuilder(
                messagesEnum.getOperationCode(),
                customMessage,
                "");
        return ResponseEntity.status(HttpStatus.valueOf(messagesEnum.getCode())).body(body);
    }

    public static ResponseEntity<ResponseBuilder> handleError(Throwable err) {
        if (err instanceof CustomException cEx) {
            MessagesEnum msg = MessagesEnum.findByOpCode(cEx.getOpcode());
            if (msg == null) {
                msg = MessagesEnum.UNKNOWN_ERROR;
            }
            if (log.isErrorEnabled()) {
                log.error("ERROR [{}]: {}", cEx.getClientCode(), msg.getMessage(), err);
            }
            // Un mensaje igual al del catalogo se traduce; uno propio de la excepcion se respeta tal cual.
            boolean catalogMessage = cEx.getMessage() == null || cEx.getMessage().equals(msg.getMessage());
            return error(msg, catalogMessage ? Messages.of(msg) : cEx.getMessage());
        }
        // Archivo por encima de spring.servlet.multipart.max-file-size: mismo error que el limite del caso de uso.
        if (err instanceof MaxUploadSizeExceededException) {
            log.warn("ERROR [413]: upload too large");
            return error(MessagesEnum.IMAGE_TOO_LARGE);
        }
        if (err instanceof MultipartException || err instanceof MissingServletRequestPartException
                || err instanceof MissingServletRequestParameterException) {
            log.warn("ERROR [400]: bad multipart request ({})", err.getClass().getSimpleName());
            return error(MessagesEnum.BAD_REQUEST);
        }
        // Datos de entrada invalidos (@Valid o cuerpo ilegible): es un error del cliente, no un fallo desconocido.
        if (err instanceof IllegalArgumentException || err instanceof MethodArgumentNotValidException
                || err instanceof HttpMessageNotReadableException) {
            // Sin la excepcion completa: su mensaje trae el valor rechazado (puede ser un cuerpo de megas escrito por
            // cualquiera) y llenaria el log. Basta con saber que campos fallaron.
            log.warn("ERROR [400]: bad input ({})", describeBadInput(err));
            return error(MessagesEnum.BAD_REQUEST);
        }
        // Sin conexiones libres en el pool (o la base no responde): es saturacion, no un fallo del codigo. 503 con
        // Retry-After para que el cliente reintente en vez de un 500 que parece un bug.
        if (isDatabaseSaturated(err)) {
            log.warn("ERROR [503]: database connections unavailable", err);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("Retry-After", "5")
                    .body(error(MessagesEnum.SERVICE_UNAVAILABLE).getBody());
        }
        log.error("ERROR [UNKNOWN]", err);
        return error(MessagesEnum.UNKNOWN_ERROR);
    }

    private static String describeBadInput(Throwable err) {
        if (err instanceof MethodArgumentNotValidException invalid) {
            return "invalid fields " + invalid.getBindingResult().getFieldErrors().stream()
                    .map(FieldError::getField).distinct().toList();
        }
        return err.getClass().getSimpleName();
    }

    private static boolean isDatabaseSaturated(Throwable err) {
        for (Throwable t = err; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof CannotCreateTransactionException || t instanceof SQLTransientConnectionException
                    || t instanceof QueryTimeoutException) {
                return true;
            }
        }
        return false;
    }
}
