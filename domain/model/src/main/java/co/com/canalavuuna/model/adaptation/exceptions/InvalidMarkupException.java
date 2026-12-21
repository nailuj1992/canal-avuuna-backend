package co.com.canalavuuna.model.adaptation.exceptions;

/** Un fragmento adaptado no respeta el marcado (etiquetas desconocidas o desequilibradas) o falta en la respuesta. */
public class InvalidMarkupException extends RuntimeException {

    public InvalidMarkupException(String message) {
        super(message);
    }
}
