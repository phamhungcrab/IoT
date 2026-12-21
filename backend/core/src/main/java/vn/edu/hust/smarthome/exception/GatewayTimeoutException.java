package vn.edu.hust.smarthome.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import vn.edu.hust.smarthome.common.api.exception.LocalizedRuntimeException;

@ResponseStatus(HttpStatus.GATEWAY_TIMEOUT)
public class GatewayTimeoutException extends LocalizedRuntimeException {

    public GatewayTimeoutException(String messageOrKey, Object... args) {
        super(messageOrKey, args);
    }
}
