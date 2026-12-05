package com.zyneonstudios.apex.connect.server.realtime;

import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

import com.zyneonstudios.apex.connect.protocol.ApexProtocol;
import com.zyneonstudios.apex.connect.server.auth.AccessTokenService;

/**
 * Registers the WebSocket endpoint.
 * <p>
 * The handshake is a normal request to {@code /v1/ws} and is authenticated by the security filter
 * chain; the interceptor additionally stores the access token's expiry in the session.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSocket
class RealtimeConfiguration implements WebSocketConfigurer {

    /**
     * Scheme prefix of the authorization header.
     */
    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * The WebSocket handler.
     */
    private final RealtimeHandler handler;

    /**
     * Resolves access tokens during the handshake.
     */
    private final AccessTokenService accessTokens;

    /**
     * Creates the configuration.
     *
     * @param handler      the WebSocket handler
     * @param accessTokens resolves access tokens during the handshake
     */
    RealtimeConfiguration(RealtimeHandler handler, AccessTokenService accessTokens) {
        this.handler = handler;
        this.accessTokens = accessTokens;
    }

    /**
     * Registers the handler at {@link ApexProtocol#WEBSOCKET_PATH}. No origins are allowed, so
     * browsers cannot open the endpoint; the NEX backend sends no {@code Origin} header.
     *
     * @param registry the handler registry
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, ApexProtocol.WEBSOCKET_PATH)
                .addInterceptors(new TokenHandshakeInterceptor());
    }

    /**
     * Limits the size of incoming frames.
     *
     * @return the container configuration
     */
    @Bean
    static ServletServerContainerFactoryBean webSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(RealtimeLimits.MAX_FRAME_BYTES);
        container.setMaxBinaryMessageBufferSize(1024);
        return container;
    }

    /**
     * Copies the resolved access token into the WebSocket session attributes.
     */
    private final class TokenHandshakeInterceptor implements HandshakeInterceptor {

        /**
         * Creates the interceptor.
         */
        TokenHandshakeInterceptor() {
        }

        /**
         * Resolves the bearer token of the handshake; rejects the handshake without a valid one.
         *
         * @param request    the handshake request
         * @param response   the handshake response
         * @param wsHandler  the target handler
         * @param attributes the session attributes
         * @return {@code true} if the token is valid
         */
        @Override
        public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler wsHandler, Map<String, Object> attributes) {
            String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
                return false;
            }
            return accessTokens.resolve(header.substring(BEARER_PREFIX.length()).strip())
                    .map(token -> {
                        attributes.put(RealtimeHandler.TOKEN_ATTRIBUTE, token);
                        return true;
                    })
                    .orElse(false);
        }

        /**
         * Does nothing.
         *
         * @param request   the handshake request
         * @param response  the handshake response
         * @param wsHandler the target handler
         * @param exception an exception raised during the handshake, or {@code null}
         */
        @Override
        public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Exception exception) {
        }
    }
}
