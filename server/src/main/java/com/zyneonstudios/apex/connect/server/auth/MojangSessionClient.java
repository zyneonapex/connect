package com.zyneonstudios.apex.connect.server.auth;

import java.util.Optional;

import com.zyneonstudios.apex.connect.server.error.ApexException;

/**
 * Client for the Mojang session server.
 */
public interface MojangSessionClient {

    /**
     * Asks Mojang whether a player joined with the given server id.
     *
     * @param username Minecraft name the client claims
     * @param serverId server id of the login challenge
     * @return the confirmed profile, or empty if Mojang did not confirm the join
     * @throws ApexException with {@code mojang_unavailable} if Mojang cannot be reached
     */
    Optional<MojangProfile> hasJoined(String username, String serverId);
}
