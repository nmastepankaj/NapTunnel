package com.codingnap.naptunnel.server.config;

import com.codingnap.naptunnel.server.ratelimit.ControlPlaneRateLimitInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final TunnelProperties properties;
    private final ControlPlaneRateLimitInterceptor rateLimitInterceptor;

    public CorsConfig(
            TunnelProperties properties,
            ControlPlaneRateLimitInterceptor rateLimitInterceptor
    ) {
        this.properties = properties;
        this.rateLimitInterceptor = rateLimitInterceptor;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] patterns = properties.corsOriginPatterns().toArray(String[]::new);
        registry.addMapping("/_tunnel/**")
                .allowedOriginPatterns(patterns)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "X-Admin-Key")
                .exposedHeaders("Retry-After", "X-RateLimit-Limit", "X-RateLimit-Remaining", "X-RateLimit-Reset")
                .allowCredentials(true)
                .maxAge(3600);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/_tunnel/api/**", "/_tunnel/admin/**");
    }
}
