package com.zyneonstudios.apex.connect.server.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.error.ProblemFields;

/**
 * Turns exceptions from controllers into problem responses with Apex error codes.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    /**
     * Logger for unexpected errors.
     */
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /**
     * Creates the handler. Only used by Spring.
     */
    ApiExceptionHandler() {
    }

    /**
     * Handles expected errors.
     *
     * @param exception the error
     * @return the problem response
     */
    @ExceptionHandler(ApexException.class)
    ResponseEntity<ProblemDetail> handleApexException(ApexException exception) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(exception.status());
        if (exception.retryAfter() != null) {
            response.header(HttpHeaders.RETRY_AFTER, Problems.retryAfterSeconds(exception.retryAfter()));
        }
        ProblemDetail problem = Problems.of(exception.status(), exception.code(), exception.getMessage());
        exception.properties().forEach(problem::setProperty);
        return response.body(problem);
    }

    /**
     * Handles unexpected errors without leaking details to the client.
     *
     * @param exception the error
     * @return a generic {@code 500 internal_error} problem response
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception exception) {
        LOG.error("Unhandled exception", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Problems.of(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                        "An unexpected error occurred."));
    }

    /**
     * Adds the Apex error code to problem responses created by Spring MVC itself, for example for
     * malformed JSON or unknown paths.
     *
     * @param body       response body created by Spring MVC
     * @param headers    response headers
     * @param statusCode response status
     * @param request    the current request
     * @return the response with the error code added
     */
    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey(ProblemFields.CODE))) {
            problem.setProperty(ProblemFields.CODE, Problems.defaultCode(statusCode).code());
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }
}
