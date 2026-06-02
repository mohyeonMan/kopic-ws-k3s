package io.jhpark.kopic.ws.common.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "kopic.drain")
public record DrainProperties(
	Duration timeout,
	Duration pollInterval
) {

	public DrainProperties {
		timeout = normalize(timeout, Duration.ofSeconds(3600));
		pollInterval = normalize(pollInterval, Duration.ofSeconds(60));
	}

	private static Duration normalize(Duration value, Duration defaultValue) {
		return value == null || value.isZero() || value.isNegative() ? defaultValue : value;
	}
}
