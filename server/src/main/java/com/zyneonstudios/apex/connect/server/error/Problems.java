package com.zyneonstudios.apex.connect.server.error;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.error.ProblemFields;

/**
 * Creates problem documents with Apex error codes.
 */
public final class Problems {

    /**
     * Prevents instantiation of this utility class.
     */
    private Problems() {
    }

    /**
     * Creates a problem detail.
     *
     * @param status HTTP status
     * @param code   error code
     * @param detail human-readable explanation
     * @return the problem detail including the {@value ProblemFields#CODE} property
     */
    public static ProblemDetail of(HttpStatusCode status, ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty(ProblemFields.CODE, code.code());
        return problem;
    }

    /**
     * Creates a problem document as a plain map, for places that write JSON without Spring MVC.
     *
     * @param status HTTP status
     * @param code   error code
     * @param detail human-readable explanation
     * @return the problem document with {@code type}, {@code title}, {@code status},
     *         {@code detail} and {@value ProblemFields#CODE}
     */
    public static Map<String, Object> asMap(HttpStatusCode status, ErrorCode code, String detail) {
        ProblemDetail problem = of(status, code, detail);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", problem.getType() == null ? "about:blank" : problem.getType().toString());
        body.put("title", problem.getTitle());
        body.put("status", problem.getStatus());
        body.put("detail", problem.getDetail());
        body.put(ProblemFields.CODE, code.code());
        return body;
    }

    /**
     * Maps an HTTP status to the generic error code used when no specific code is known.
     *
     * @param status HTTP status
     * @return the generic error code for the status
     */
    public static ErrorCode defaultCode(HttpStatusCode status) {
        return switch (status.value()) {
            case 401 -> ErrorCode.UNAUTHORIZED;
            case 403 -> ErrorCode.FORBIDDEN;
            case 404 -> ErrorCode.NOT_FOUND;
            case 409 -> ErrorCode.CONFLICT;
            case 429 -> ErrorCode.RATE_LIMITED;
            default -> status.is4xxClientError() ? ErrorCode.INVALID_REQUEST : ErrorCode.INTERNAL_ERROR;
        };
    }

    /**
     * Formats a delay as the value of a {@code Retry-After} header.
     *
     * @param retryAfter the delay
     * @return whole seconds, rounded up, at least one
     */
    public static String retryAfterSeconds(Duration retryAfter) {
        long millis = Math.max(1, retryAfter.toMillis());
        return Long.toString((millis + 999) / 1000);
    }
}
