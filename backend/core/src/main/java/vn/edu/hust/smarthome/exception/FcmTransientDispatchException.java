package vn.edu.hust.smarthome.exception;

/**
 * Thrown when a batch-level transient failure prevents contacting FCM at all,
 * allowing Kafka's error handler to retry or route the record to the DLT.
 */
public class FcmTransientDispatchException extends RuntimeException {
    public FcmTransientDispatchException(String message, Throwable cause) {
        super(message, cause);
    }
}
