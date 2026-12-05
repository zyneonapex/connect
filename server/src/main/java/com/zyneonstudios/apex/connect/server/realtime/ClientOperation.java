package com.zyneonstudios.apex.connect.server.realtime;

import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;

/**
 * Handler for one type of client operation received over the WebSocket. Implementations are
 * Spring beans in the feature packages, for example typing indicators in {@code chat}.
 *
 * @param <T> type of the operation's data
 */
public interface ClientOperation<T> {

    /**
     * Returns the operation type this handler accepts.
     *
     * @return the type, see {@link com.zyneonstudios.apex.connect.protocol.realtime.EventTypes}
     */
    String type();

    /**
     * Returns the class the operation's data is converted to.
     *
     * @return the data class
     */
    Class<T> dataType();

    /**
     * Handles the operation. Expected failures are reported by throwing
     * {@link com.zyneonstudios.apex.connect.server.error.ApexException}, which is sent to the
     * client as an {@code error} event.
     *
     * @param caller the user of the connection
     * @param data   the converted data, may be {@code null}
     */
    void handle(ApexPrincipal caller, T data);
}
