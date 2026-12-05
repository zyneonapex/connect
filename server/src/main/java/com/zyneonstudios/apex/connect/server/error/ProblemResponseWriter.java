package com.zyneonstudios.apex.connect.server.error;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;

import tools.jackson.databind.json.JsonMapper;

/**
 * Writes problem responses directly to the servlet response, for code that runs outside of Spring
 * MVC such as security filters.
 */
@Component
public class ProblemResponseWriter {

    /**
     * JSON mapper used to serialize the problem document.
     */
    private final JsonMapper jsonMapper;

    /**
     * Creates the writer.
     *
     * @param jsonMapper JSON mapper used to serialize the problem document
     */
    ProblemResponseWriter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /**
     * Writes a problem response.
     *
     * @param response the servlet response, must not be committed yet
     * @param status   HTTP status
     * @param code     error code
     * @param detail   human-readable explanation
     * @throws IOException if the response cannot be written
     */
    public void write(HttpServletResponse response, HttpStatus status, ErrorCode code, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(jsonMapper.writeValueAsString(Problems.asMap(status, code, detail)));
    }
}
