package com.zyneonstudios.apex.connect.protocol.realtime;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;

/**
 * Data of the {@code error} event: a client operation failed. The envelope's {@code ref} is
 * the {@code ref} of the operation.
 *
 * @param code   error code
 * @param detail human-readable explanation
 */
public record OperationError(ErrorCode code, String detail) {
}
