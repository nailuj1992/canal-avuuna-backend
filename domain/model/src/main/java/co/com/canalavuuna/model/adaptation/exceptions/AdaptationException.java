package co.com.canalavuuna.model.adaptation.exceptions;

import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.model.messages.MessagesEnum;

/** Errores de las adaptaciones; {@code detail} explica cual (nunca datos sensibles ni claves). */
public class AdaptationException extends BusinessException {

    private AdaptationException(MessagesEnum message, String detail) {
        super(message.getMessage(), message.getOperationCode(), message.getCode(), detail == null ? "" : detail);
    }

    public static AdaptationException invalid(String detail) {
        return new AdaptationException(MessagesEnum.ADAPTATION_INVALID, detail);
    }

    public static AdaptationException unsupportedLocale() {
        return new AdaptationException(MessagesEnum.ADAPTATION_LOCALE_UNSUPPORTED, null);
    }

    public static AdaptationException sourceEmpty() {
        return new AdaptationException(MessagesEnum.ADAPTATION_SOURCE_EMPTY, null);
    }

    public static AdaptationException invalidTerm(String detail) {
        return new AdaptationException(MessagesEnum.GLOSSARY_TERM_INVALID, detail);
    }

    public static AdaptationException notFound() {
        return new AdaptationException(MessagesEnum.ADAPTATION_NOT_FOUND, null);
    }

    public static AdaptationException notAvailable() {
        return new AdaptationException(MessagesEnum.ADAPTATION_NOT_AVAILABLE, null);
    }

    public static AdaptationException termNotFound() {
        return new AdaptationException(MessagesEnum.GLOSSARY_TERM_NOT_FOUND, null);
    }

    public static AdaptationException conflict() {
        return new AdaptationException(MessagesEnum.ADAPTATION_CONFLICT, null);
    }

    public static AdaptationException wrongState(String detail) {
        return new AdaptationException(MessagesEnum.ADAPTATION_WRONG_STATE, detail);
    }

    public static AdaptationException staleProposal() {
        return new AdaptationException(MessagesEnum.ADAPTATION_STALE_PROPOSAL, null);
    }

    public static AdaptationException duplicateTerm() {
        return new AdaptationException(MessagesEnum.GLOSSARY_TERM_DUPLICATE, null);
    }

    public static AdaptationException sourceTooLarge(String detail) {
        return new AdaptationException(MessagesEnum.ADAPTATION_SOURCE_TOO_LARGE, detail);
    }

    public static AdaptationException limitReached() {
        return new AdaptationException(MessagesEnum.ADAPTATION_LIMIT_REACHED, null);
    }

    public static AdaptationException notConfigured() {
        return new AdaptationException(MessagesEnum.ADAPTATION_NOT_CONFIGURED, null);
    }
}
