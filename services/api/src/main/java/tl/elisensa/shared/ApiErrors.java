package tl.elisensa.shared;

import java.util.NoSuchElementException;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Errors as RFC 9457 problem details. Messages are translation keys the frontend shows in 3 languages.
 * Security (ADR 0034, OWASP A05 / ASVS V7): only our own keys ("err.*", "val.*") ever reach the client; any other
 * message (a library's text, SQL, class names) is replaced by a generic key and logged on the server only.
 */
@RestControllerAdvice
public class ApiErrors {

    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);
    private static final Pattern KEY = Pattern.compile("(err|val)\\.[A-Za-z0-9_.]+");

    /** Our translation key, or the fallback when the message is anything else. */
    static String safe(String message, String fallback) {
        return message != null && KEY.matcher(message).matches() ? message : fallback;
    }

    @ExceptionHandler(NoSuchElementException.class)
    ProblemDetail notFound(NoSuchElementException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, safe(e.getMessage(), "err.notFound"));
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail conflict(IllegalStateException e) {
        if (!KEY.matcher(String.valueOf(e.getMessage())).matches()) log.warn("Conflict without a key", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, safe(e.getMessage(), "err.generic"));
    }

    @ExceptionHandler(MissingDocumentsException.class)
    ProblemDetail missingDocuments(MissingDocumentsException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, safe(e.getMessage(), "err.generic"));
        p.setProperty("missing", e.missing());
        return p;
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    ProblemDetail unavailable(ServiceUnavailableException e) {
        log.warn("Dependency unavailable: {}", e.getMessage(), e.getCause());
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, safe(e.getMessage(), "err.generic"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tooLarge(MaxUploadSizeExceededException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "err.fileTooLarge");
    }

    /**
     * Invalid request body: one translation key per field (val.required, val.format, ...), so the screens can say which
     * field is wrong in the user's language. Field names only: values are never echoed (they may be personal data).
     */
    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    ProblemDetail invalid(org.springframework.web.bind.MethodArgumentNotValidException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "err.validation");
        java.util.Map<String, String> fields = new java.util.TreeMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> fields.putIfAbsent(f.getField(), key(f.getCode())));
        p.setProperty("fields", fields);
        return p;
    }

    /** Unreadable body (bad JSON, wrong type such as text for a number or an unknown option). */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    ProblemDetail unreadable(org.springframework.http.converter.HttpMessageNotReadableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "err.badRequest");
    }

    static String key(String constraint) {
        if (constraint == null) return "val.invalid";
        return switch (constraint) {
            case "NotBlank", "NotNull", "NotEmpty" -> "val.required";
            case "Size" -> "val.tooLong";
            case "Pattern" -> "val.format";
            case "Min", "DecimalMin", "Positive", "PositiveOrZero" -> "val.tooSmall";
            case "Max", "DecimalMax" -> "val.tooLarge";
            default -> "val.invalid";
        };
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, safe(e.getMessage(), "err.badRequest"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail forbidden(AccessDeniedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "err.forbidden");
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail unauthenticated(AuthenticationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "err.notAuthenticated");
    }

    /**
     * Everything else. Spring's own request errors (wrong method, missing parameter, unknown path...) keep their status
     * with a generic key; anything unexpected is a 500 with "err.generic", the details only in the server log.
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        if (e instanceof ErrorResponse er) {
            HttpStatusCode status = er.getStatusCode();
            String k = status.value() == 404 ? "err.notFound" : status.is4xxClientError() ? "err.badRequest" : "err.generic";
            return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, k));
        }
        log.error("Unexpected error", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "err.generic"));
    }
}
