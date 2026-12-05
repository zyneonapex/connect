package com.zyneonstudios.apex.connect.server.attachment;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.server.config.ApexProperties;

/**
 * Blob store on the local file system: {@code <root>/attachments/<key>}, temporary files in
 * {@code <root>/tmp}.
 */
@Component
class FileSystemBlobStore implements BlobStore {

    /**
     * Directory of stored content.
     */
    private final Path attachments;

    /**
     * Directory of incomplete uploads.
     */
    private final Path temporary;

    /**
     * Creates the store and its directories.
     *
     * @param properties server configuration
     * @throws IOException if the directories cannot be created
     */
    FileSystemBlobStore(ApexProperties properties) throws IOException {
        Path root = properties.storage().root().toAbsolutePath().normalize();
        this.attachments = Files.createDirectories(root.resolve("attachments"));
        this.temporary = Files.createDirectories(root.resolve("tmp"));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void put(String key, InputStream input) throws IOException {
        Path target = resolve(key);
        Path temp = temporary.resolve(UUID.randomUUID() + ".part");
        try {
            Files.copy(input, temp);
            Files.createDirectories(target.getParent());
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public InputStream open(String key) throws IOException {
        return Files.newInputStream(resolve(key));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void delete(String key) throws IOException {
        Files.deleteIfExists(resolve(key));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long usableSpace() throws IOException {
        return Files.getFileStore(attachments).getUsableSpace();
    }

    /**
     * Resolves a key below the attachment directory.
     *
     * @param key storage key
     * @return the file path
     */
    private Path resolve(String key) {
        Path path = attachments.resolve(key).normalize();
        if (!path.startsWith(attachments)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return path;
    }
}
