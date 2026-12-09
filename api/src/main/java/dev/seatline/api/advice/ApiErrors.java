package dev.seatline.api.advice;

import java.util.List;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiErrors extends ResponseEntityExceptionHandler {
    record FieldIssue(String field, String message) {}

    @org.springframework.web.bind.annotation.ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ResponseEntity<ProblemDetail> denied() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access denied.");
        problem.setProperty("code", "ACCESS_DENIED");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception ex) {
        logger.error("Unhandled API failure", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
            "The service could not complete the request.");
        problem.setProperty("code", "INTERNAL_ERROR");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = body instanceof ProblemDetail existing
            ? existing : ProblemDetail.forStatus(status);
        String code = "HTTP_" + status.value();
        if (ex instanceof MethodArgumentNotValidException invalid) {
            code = "VALIDATION_FAILED";
            List<FieldIssue> issues = invalid.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldIssue(error.getField(), error.getDefaultMessage())).toList();
            problem.setProperty("errors", issues);
            problem.setDetail("Review the fields listed in errors.");
        } else if (ex instanceof ResponseStatusException failure && failure.getReason() != null) {
            String reason = failure.getReason();
            if (reason.matches("[A-Z][A-Z_]+")) code = reason;
            problem.setDetail(reason);
        } else if (status.value() == 400) {
            code = "INVALID_REQUEST";
            problem.setDetail("Check the request body, path parameters and headers.");
        }
        problem.setProperty("code", code);
        return super.handleExceptionInternal(ex, problem, headers, status, request);
    }
}
