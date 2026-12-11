package co.com.canalavuuna.model.exception;

import co.com.canalavuuna.model.messages.MessagesEnum;

public class BusinessException extends CustomException {

    public BusinessException(String message, String code, int clientCode) {
        super(message, code, clientCode);
    }

    public BusinessException(String message, String code, int clientCode, String... details) {
        super(message, code, clientCode, null, details);
    }

    public static BusinessException fromMessage(MessagesEnum messagesEnum) {
        return new BusinessException(
                messagesEnum.getMessage(),
                messagesEnum.getOperationCode(),
                messagesEnum.getCode()
        );
    }

    public static BusinessException fromMessage(MessagesEnum messagesEnum, String customMessage) {
        return new BusinessException(
                customMessage,
                messagesEnum.getOperationCode(),
                messagesEnum.getCode()
        );
    }
}
