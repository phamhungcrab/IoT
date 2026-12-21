package vn.edu.hust.smarthome.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import vn.edu.hust.smarthome.common.api.exception.LocalizedRuntimeException;

@ResponseStatus(HttpStatus.BAD_GATEWAY)
public class BadGatewayException extends LocalizedRuntimeException {

    public BadGatewayException(String messageOrKey, Object... args) {
        super(messageOrKey, args);
    }
}
