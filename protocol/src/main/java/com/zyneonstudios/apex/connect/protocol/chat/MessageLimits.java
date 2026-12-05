package com.zyneonstudios.apex.connect.protocol.chat;

/**
 * Limits for messages and message history.
 */
public final class MessageLimits {

    /**
     * Maximum length of a message text in characters.
     */
    public static final int MAX_BODY_LENGTH = 4000;

    /**
     * Default number of messages per history page.
     */
    public static final int DEFAULT_PAGE_SIZE = 50;

    /**
     * Maximum number of messages per history page.
     */
    public static final int MAX_PAGE_SIZE = 100;

    /**
     * Prevents instantiation of this constants class.
     */
    private MessageLimits() {
    }
}
