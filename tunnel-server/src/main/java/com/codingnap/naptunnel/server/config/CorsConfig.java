package com.codingnap.naptunnel.server.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final TunnelProperties properties;

    public CorsConfig(TunnelProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] patterns = properties.corsOriginPatterns().toArray(String[]::new);
        registry.addMapping("/_tunnel/**")
                .allowedOriginPatterns(patterns)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "X-Admin-Key")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
