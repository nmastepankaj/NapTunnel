package com.codingnap.naptunnel.server.config;

import com.codingnap.naptunnel.common.protocol.ProtocolConstants;
import com.codingnap.naptunnel.server.control.TunnelHandshakeInterceptor;
import com.codingnap.naptunnel.server.control.TunnelWebSocketHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final TunnelWebSocketHandler tunnelWebSocketHandler;
    private final TunnelHandshakeInterceptor handshakeInterceptor;

    public WebSocketConfig(
            TunnelWebSocketHandler tunnelWebSocketHandler,
            TunnelHandshakeInterceptor handshakeInterceptor
    ) {
        this.tunnelWebSocketHandler = tunnelWebSocketHandler;
        this.handshakeInterceptor = handshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(tunnelWebSocketHandler, ProtocolConstants.WS_CONNECT_PATH)
                .addInterceptors(handshakeInterceptor)
                .setAllowedOrigins("*");
    }

    @Bean
    public ServletServerContainerFactoryBean createWebSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxBinaryMessageBufferSize(512 * 1024); // 512 KB (chunks are 64 KB)
        container.setMaxTextMessageBufferSize(64 * 1024);
        container.setMaxSessionIdleTimeout(90_000L);
        return container;
    }
}
