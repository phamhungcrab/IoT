package vn.edu.hust.smarthome.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Pattern CAMEL_BOUNDARY = Pattern.compile("([a-z0-9])([A-Z])");
    private static final Pattern ACRONYM_BOUNDARY = Pattern.compile("([A-Z]+)([A-Z][a-z])");

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadRequest(BadRequestException ex) {
        return buildError(HttpStatus.BAD_REQUEST, ex.resolveLocalizedMessage());
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthorized(UnauthorizedException ex) {
        return buildError(HttpStatus.UNAUTHORIZED, ex.resolveLocalizedMessage());
    }

    @ExceptionHandler({BadCredentialsException.class, AuthenticationException.class})
    public ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException ex) {
        String key;
        if (ex instanceof DisabledException) {
            key = "auth.error.account_disabled";
        } else if (ex instanceof BadCredentialsException) {
            key = "auth.error.invalid_credentials";
        } else {
            key = "error.unauthorized";
        }
        return buildError(HttpStatus.UNAUTHORIZED, I18nMessages.msg(key));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiResponse<Void>> handleForbidden(ForbiddenException ex) {
        return buildError(HttpStatus.FORBIDDEN, ex.resolveLocalizedMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        return buildError(HttpStatus.FORBIDDEN, I18nMessages.msg("error.access_denied"));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException ex) {
        return buildError(HttpStatus.NOT_FOUND, ex.resolveLocalizedMessage());
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicate(DuplicateResourceException ex) {
        return buildError(HttpStatus.CONFLICT, ex.resolveLocalizedMessage());
    }

    @ExceptionHandler(RequestTimeoutException.class)
    public ResponseEntity<ApiResponse<Void>> handleGatewayTimeout(RequestTimeoutException ex) {
        return buildError(HttpStatus.REQUEST_TIMEOUT, ex.resolveLocalizedMessage());
    }

    @ExceptionHandler(ThingsboardApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleThingsboardApiException(ThingsboardApiException ex) {
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, ex.resolveLocalizedMessage());
    }

    @ExceptionHandler(BadGatewayException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadGateway(BadGatewayException ex) {
        return buildError(HttpStatus.BAD_GATEWAY, ex.resolveLocalizedMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("; "));
        return buildError(HttpStatus.BAD_REQUEST, I18nMessages.msg("error.validation_prefix", details));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        String details = ex.getConstraintViolations().stream()
                .map(v -> toSnakeCasePath(v.getPropertyPath().toString()) + ": " + v.getMessage())
                .collect(Collectors.joining("; "));
        return buildError(HttpStatus.BAD_REQUEST, I18nMessages.msg("error.validation_prefix", details));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return buildError(HttpStatus.BAD_REQUEST, I18nMessages.msg("error.type_mismatch", ex.getName()));
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MultipartException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleMalformedRequest(Exception ex) {
        return buildError(HttpStatus.BAD_REQUEST, I18nMessages.msg("error.validation_prefix", ex.getMessage()));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        String ct = ex.getContentType() != null ? ex.getContentType().toString() : "unknown";
        return buildError(HttpStatus.UNSUPPORTED_MEDIA_TYPE, I18nMessages.msg("error.unsupported_media_type", ct));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnhandled(Exception ex) {
        log.error("Unhandled exception in API layer", ex);
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, I18nMessages.msg("error.internal"));
    }

    private String formatFieldError(FieldError error) {
        return toSnakeCasePath(error.getField()) + ": " + error.getDefaultMessage();
    }

    private String toSnakeCasePath(String path) {
        if (path == null || path.isBlank()) {
            return path;
        }
        return Arrays.stream(path.split("\\.", -1))
                .map(segment -> {
                    String s = ACRONYM_BOUNDARY.matcher(segment).replaceAll("$1_$2");
                    s = CAMEL_BOUNDARY.matcher(s).replaceAll("$1_$2");
                    return s.toLowerCase(Locale.ROOT);
                })
                .collect(Collectors.joining("."));
    }

    private ResponseEntity<ApiResponse<Void>> buildError(HttpStatus status, String message) {
        return ResponseEntity.ok().body(ApiResponse.error(message, status));
    }
}
