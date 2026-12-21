package vn.edu.hust.smarthome.exception;

import lombok.Getter;
import org.thingsboard.client.ApiException;
import vn.edu.hust.smarthome.common.api.exception.LocalizedRuntimeException;

@Getter
public class ThingsboardApiException extends LocalizedRuntimeException {

    private final Integer statusCode;
    private final boolean timedOut;

    public ThingsboardApiException(String messageOrKey, Object... args) {
        super(messageOrKey, args);
        this.statusCode = null;
        this.timedOut = false;
    }

    public ThingsboardApiException(String message, Throwable cause) {
        super(message, cause);
        this.statusCode = (cause instanceof ApiException apiEx) ? apiEx.getCode() : null;
        this.timedOut = false;
    }

    public ThingsboardApiException(String message, Integer statusCode, boolean timedOut, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.timedOut = timedOut;
    }

}
