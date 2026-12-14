package fr.nordal.itsm.web;

import fr.nordal.itsm.shared.IdempotencyKeyReusedException;
import fr.nordal.itsm.shared.InvalidValueException;
import fr.nordal.itsm.shared.OperationNotAllowedException;
import fr.nordal.itsm.shared.ResourceNotFoundException;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Turns every error into a Problem Details response (RFC 9457) with a stable {@code code}
 * (ADR-008). Spring MVC errors come through the parent class, Spring Security errors through the
 * entry point and access denied handler of SecurityConfiguration, which delegate here.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    static final String TYPES = "https://itsm-nordal.duckdns.org/errors/";
    static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    static final String IDEMPOTENCY_KEY_REUSED = "IDEMPOTENCY_KEY_REUSED";

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** One invalid field: which one, which constraint (stable), and a message for developers. */
    record FieldError(String field, String code, String message) {}

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> authentication(AuthenticationException ex, WebRequest request) {
        return problem(
                HttpStatus.UNAUTHORIZED, "A valid access token is required (missing, invalid or expired).", request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> accessDenied(AccessDeniedException ex, WebRequest request) {
        return problem(HttpStatus.FORBIDDEN, "This request is not allowed.", request);
    }

    // A value refused by a business rule of the domain (title too short, inactive category...): same
    // answer as a request validation error, so that a client handles both the same way.
    @ExceptionHandler(InvalidValueException.class)
    ResponseEntity<Object> invalidValue(InvalidValueException ex, WebRequest request) {
        var error = new FieldError(ex.field(), "Invalid", ex.getMessage());
        return validationProblem(ex, List.of(error), new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
    }

    // Unknown, or not visible to the caller: the same answer, so that nothing is revealed (RG-12).
    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<Object> notFound(ResourceNotFoundException ex, WebRequest request) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    // Refused by the rights matrix (§11): the message says which right is missing.
    @ExceptionHandler(OperationNotAllowedException.class)
    ResponseEntity<Object> operationNotAllowed(OperationNotAllowedException ex, WebRequest request) {
        return problem(HttpStatus.FORBIDDEN, ex.getMessage(), request);
    }

    // The client reused an Idempotency-Key for another request (ADR-008, rule 14): its bug, not ours.
    @ExceptionHandler(IdempotencyKeyReusedException.class)
    ResponseEntity<Object> idempotencyKeyReused(IdempotencyKeyReusedException ex, WebRequest request) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
        body.setProperty("code", IDEMPOTENCY_KEY_REUSED);
        return complete(ResponseEntity.unprocessableContent().body(body));
    }

    // Last resort: the cause goes to the logs, never to the client (no SQL, class or stack trace).
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception ex, WebRequest request) {
        log.error("Unexpected error on {}", request.getDescription(false), ex);
        ProblemDetail body =
                ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
        body.setProperty("code", INTERNAL_ERROR);
        return complete(ResponseEntity.internalServerError().body(body));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var result = ex.getBindingResult();
        List<FieldError> errors = Stream.concat(
                        result.getFieldErrors().stream()
                                .map(e -> new FieldError(e.getField(), e.getCode(), e.getDefaultMessage())),
                        result.getGlobalErrors().stream()
                                .map(e -> new FieldError(e.getObjectName(), e.getCode(), e.getDefaultMessage())))
                .sorted(Comparator.comparing(FieldError::field).thenComparing(FieldError::code))
                .toList();
        return validationProblem(ex, errors, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldError> errors = ex.getParameterValidationResults().stream()
                .flatMap(ApiExceptionHandler::fieldErrors)
                .sorted(Comparator.comparing(FieldError::field).thenComparing(FieldError::code))
                .toList();
        return validationProblem(ex, errors, headers, status, request);
    }

    // Spring reports an unknown route as a missing static file: say it in API terms.
    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND, "No endpoint %s /%s.".formatted(ex.getHttpMethod(), ex.getResourcePath()));
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        return complete(super.handleExceptionInternal(ex, body, headers, statusCode, request));
    }

    private ResponseEntity<Object> validationProblem(
            Exception ex, List<FieldError> errors, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "The request has %d invalid value(s).".formatted(errors.size()));
        body.setTitle("Validation failed");
        body.setProperty("code", VALIDATION_FAILED);
        body.setProperty("errors", errors);
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    private static Stream<FieldError> fieldErrors(ParameterValidationResult result) {
        String parameter = result.getMethodParameter().getParameterName();
        return result.getResolvableErrors().stream()
                .map(error -> new FieldError(parameter, constraint(error), error.getDefaultMessage()));
    }

    // Codes go from the most specific (NotBlank.request.title) to the constraint name (NotBlank).
    private static String constraint(MessageSourceResolvable error) {
        String[] codes = error.getCodes();
        return codes == null || codes.length == 0 ? "Invalid" : codes[codes.length - 1];
    }

    private ResponseEntity<Object> problem(HttpStatus status, String detail, WebRequest request) {
        return complete(ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail)));
    }

    /** Adds what every problem carries: a stable code (the HTTP status name by default) and its type URI. */
    private static ResponseEntity<Object> complete(ResponseEntity<Object> response) {
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            HttpStatus status = HttpStatus.resolve(problem.getStatus());
            String code =
                    problem.getProperties() != null && problem.getProperties().get("code") instanceof String c
                            ? c
                            : status != null ? status.name() : INTERNAL_ERROR;
            problem.setProperty("code", code);
            problem.setType(URI.create(TYPES + code.toLowerCase(Locale.ROOT).replace('_', '-')));
            if (problem.getTitle() == null && status != null) {
                problem.setTitle(status.getReasonPhrase());
            }
        }
        return response;
    }
}
