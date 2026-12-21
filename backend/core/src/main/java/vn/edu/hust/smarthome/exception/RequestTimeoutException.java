package vn.edu.hust.smarthome.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import vn.edu.hust.smarthome.common.api.exception.LocalizedRuntimeException;

@ResponseStatus(HttpStatus.REQUEST_TIMEOUT)
public class RequestTimeoutException extends LocalizedRuntimeException {

    public RequestTimeoutException(String messageOrKey, Object... args) {
        super(messageOrKey, args);
    }
}
