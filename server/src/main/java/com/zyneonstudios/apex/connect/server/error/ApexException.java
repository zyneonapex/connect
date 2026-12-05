package com.zyneonstudios.apex.connect.server.error;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;

/**
 * An expected error that is reported to the client as a problem response.
 */
public class ApexException extends RuntimeException {

    /**
     * HTTP status of the problem response.
     */
    private final HttpStatus status;

    /**
     * Error code sent in the problem response.
     */
    private final ErrorCode code;

    /**
     * Optional delay for the {@code Retry-After} header, {@code null} if none.
     */
    private final Duration retryAfter;

    /**
     * Additional problem properties sent to the client.
     */
    private final Map<String, Object> properties = new LinkedHashMap<>();

    /**
     * Creates an exception without a retry delay.
     *
     * @param status HTTP status of the problem response
     * @param code   error code sent to the client
     * @param detail human-readable explanation sent to the client; must not contain secrets
     */
    public ApexException(HttpStatus status, ErrorCode code, String detail) {
        this(status, code, detail, null);
    }

    /**
     * Creates an exception.
     *
     * @param status     HTTP status of the problem response
     * @param code       error code sent to the client
     * @param detail     human-readable explanation sent to the client; must not contain secrets
     * @param retryAfter delay for the {@code Retry-After} header, or {@code null}
     */
    public ApexException(HttpStatus status, ErrorCode code, String detail, Duration retryAfter) {
        super(detail, null, false, false);
        this.status = status;
        this.code = code;
        this.retryAfter = retryAfter;
    }

    /**
     * Creates a {@code 400 invalid_request} exception.
     *
     * @param detail explanation of what is invalid
     * @return the exception
     */
    public static ApexException invalidRequest(String detail) {
        return new ApexException(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, detail);
    }

    /**
     * Creates a {@code 404 not_found} exception.
     *
     * @param detail explanation of what was not found
     * @return the exception
     */
    public static ApexException notFound(String detail) {
        return new ApexException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, detail);
    }

    /**
     * Creates a {@code 429 rate_limited} exception.
     *
     * @param retryAfter time until the request may be repeated
     * @return the exception
     */
    public static ApexException rateLimited(Duration retryAfter) {
        return new ApexException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED,
                "Too many requests.", retryAfter);
    }

    /**
     * Returns the HTTP status of the problem response.
     *
     * @return the HTTP status
     */
    public HttpStatus status() {
        return status;
    }

    /**
     * Returns the error code sent to the client.
     *
     * @return the error code
     */
    public ErrorCode code() {
        return code;
    }

    /**
     * Adds a property to the problem response.
     *
     * @param name  property name, one of the constants in
     *              {@link com.zyneonstudios.apex.connect.protocol.error.ProblemFields}
     * @param value property value; {@code null} values are not added
     * @return this exception
     */
    public ApexException withProperty(String name, Object value) {
        if (value != null) {
            properties.put(name, value);
        }
        return this;
    }

    /**
     * Returns the additional problem properties.
     *
     * @return the properties, in insertion order
     */
    public Map<String, Object> properties() {
        return Map.copyOf(properties);
    }

    /**
     * Returns the delay for the {@code Retry-After} header.
     *
     * @return the delay, or {@code null} if the response has no such header
     */
    public Duration retryAfter() {
        return retryAfter;
    }
}
