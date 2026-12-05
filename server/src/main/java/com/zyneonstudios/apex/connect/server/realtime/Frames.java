package com.zyneonstudios.apex.connect.server.realtime;

import java.time.Clock;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.protocol.ApexProtocol;
import com.zyneonstudios.apex.connect.protocol.realtime.Envelope;
import com.zyneonstudios.apex.connect.server.db.Uuids;

import tools.jackson.databind.json.JsonMapper;

/**
 * Serializes server events into WebSocket frames.
 */
@Component
class Frames {

    /**
     * JSON mapper of the application.
     */
    private final JsonMapper json;

    /**
     * Application clock, for event ids.
     */
    private final Clock clock;

    /**
     * Creates the serializer.
     *
     * @param json  JSON mapper of the application
     * @param clock application clock
     */
    Frames(JsonMapper json, Clock clock) {
        this.json = json;
        this.clock = clock;
    }

    /**
     * Serializes an event with a new event id.
     *
     * @param type event type
     * @param ref  correlation id of the client operation this event answers, or {@code null}
     * @param data event data
     * @return the frame as JSON
     */
    String event(String type, String ref, Object data) {
        return json.writeValueAsString(new Envelope(ApexProtocol.VERSION, type, Uuids.v7(clock.instant()), ref, data));
    }
}
