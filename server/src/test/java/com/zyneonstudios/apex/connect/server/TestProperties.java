package com.zyneonstudios.apex.connect.server;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.springframework.util.unit.DataSize;

import com.zyneonstudios.apex.connect.protocol.access.AccessMode;
import com.zyneonstudios.apex.connect.server.config.ApexProperties;

/**
 * Builds {@link ApexProperties} for unit tests.
 */
public final class TestProperties {

    /**
     * Prevents instantiation of this utility class.
     */
    private TestProperties() {
    }

    /**
     * Returns properties with the production defaults.
     *
     * @return the properties
     */
    public static ApexProperties defaults() {
        return withMojangUrl(URI.create("https://sessionserver.mojang.com"));
    }

    /**
     * Returns properties with the production defaults and a custom Mojang session server URL.
     *
     * @param mojangUrl base URL of the session server
     * @return the properties
     */
    public static ApexProperties withMojangUrl(URI mojangUrl) {
        return new ApexProperties(
                new ApexProperties.Storage(Path.of("build/test-files"), DataSize.ofGigabytes(0)),
                new ApexProperties.Attachments(Duration.ofDays(14), DataSize.ofMegabytes(25), DataSize.ofMegabytes(500),
                        Duration.ofMinutes(5), null),
                new ApexProperties.Auth(Duration.ofMinutes(2), Duration.ofHours(1), Duration.ofDays(60),
                        List.of("nex-app")),
                new ApexProperties.Mojang(mojangUrl, Duration.ofSeconds(2)),
                new ApexProperties.Access(AccessMode.ALLOWLIST),
                new ApexProperties.Rtc(List.of(), List.of(), null, Duration.ofMinutes(10)));
    }
}
