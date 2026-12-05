package com.zyneonstudios.apex.connect.server.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests of file name sanitizing.
 */
class FileNamesTest {

    /**
     * Creates the test.
     */
    FileNamesTest() {
    }

    /**
     * Path separators, reserved characters and trailing dots are removed.
     */
    @Test
    void sanitize() {
        assertEquals("_.._etc_passwd", FileNames.sanitize("%2F..%2Fetc%2Fpasswd"));
        assertEquals("a_b_c.txt", FileNames.sanitize("a%3Ab%5Cc.txt"));
        assertEquals("evil.exe", FileNames.sanitize("evil.exe.%20."));
        assertEquals("a+b.txt", FileNames.sanitize("a+b.txt"));
        assertNull(FileNames.sanitize("..."));
        assertNull(FileNames.sanitize("%ZZ"));
        assertEquals(255, FileNames.sanitize("x".repeat(300) + ".png").length());
        assertTrue(FileNames.sanitize("x".repeat(300) + ".png").endsWith(".png"));
    }

    /**
     * Blocked extensions are recognized case-insensitively.
     */
    @Test
    void blocked() {
        assertTrue(FileNames.blocked("Setup.EXE"));
        assertTrue(FileNames.blocked(FileNames.sanitize("run.sh.")));
        assertFalse(FileNames.blocked("mod.jar"));
        assertEquals("application/octet-stream", FileNames.contentType("file.html"));
    }
}
