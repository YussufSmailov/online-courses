package kz.onlinecourses.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("gateway.cors")
public record GatewayCorsProperties(String allowedOrigin) {

    public GatewayCorsProperties {
        if (allowedOrigin == null || allowedOrigin.isBlank()) {
            throw new IllegalArgumentException(
                    "gateway.cors.allowed-origin is not set: define the CORS_ALLOWED_ORIGIN environment variable");
        }
    }
}
