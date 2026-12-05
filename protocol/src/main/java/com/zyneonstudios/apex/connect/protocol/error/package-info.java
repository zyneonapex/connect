/**
 * Error codes and problem response conventions.
 * <p>
 * Every error response of the REST API is an RFC 9457 problem document
 * ({@code application/problem+json}) with an additional {@value ProblemFields#CODE} property that
 * holds an {@link com.zyneonstudios.apex.connect.protocol.error.ErrorCode}.
 */
package com.zyneonstudios.apex.connect.protocol.error;
