/**
 * Authentication: Mojang join handshake, opaque access and refresh tokens, sessions and the
 * bearer token filter.
 * <p>
 * The server never sees a Microsoft or Minecraft token. Access tokens live in memory only;
 * refresh tokens are stored as SHA-256 hashes and rotated on every use. A session is one refresh
 * token family.
 */
package com.zyneonstudios.apex.connect.server.auth;
