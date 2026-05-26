package io.jhpark.kopic.ws.conn.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "kopic.route-token")
public record RouteTokenProperties(String secret) {
}
