package com.zyneonstudios.apex.connect.server.attachment;

import java.io.IOException;
import java.io.InputStream;

/**
 * Stores file contents by key. Writes are atomic: a key either holds the complete content or
 * nothing.
 */
public interface BlobStore {

    /**
     * Stores content under a key. If reading the input fails, nothing is stored.
     *
     * @param key   storage key, relative path segments separated by {@code /}
     * @param input content; read until the end
     * @throws IOException if reading or writing fails
     */
    void put(String key, InputStream input) throws IOException;

    /**
     * Opens stored content.
     *
     * @param key storage key
     * @return the content; the caller closes it
     * @throws IOException if the content cannot be read
     */
    InputStream open(String key) throws IOException;

    /**
     * Deletes stored content. Missing keys are ignored.
     *
     * @param key storage key
     * @throws IOException if deleting fails
     */
    void delete(String key) throws IOException;

    /**
     * Returns the free space available for new content.
     *
     * @return free bytes
     * @throws IOException if the space cannot be determined
     */
    long usableSpace() throws IOException;
}
