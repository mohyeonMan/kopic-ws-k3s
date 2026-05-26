package io.jhpark.kopic.ws.conn.token;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.jhpark.kopic.ws.conn.config.RouteTokenProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class RouteTokenVerifier {

	private final RouteTokenProperties routeTokenProperties;
	private final Clock clock;

	@Autowired
	public RouteTokenVerifier(RouteTokenProperties routeTokenProperties) {
		this(routeTokenProperties, Clock.systemUTC());
	}

	RouteTokenVerifier(RouteTokenProperties routeTokenProperties, Clock clock) {
		this.routeTokenProperties = routeTokenProperties;
		this.clock = clock;
	}

	public RouteTokenMetadata verify(String routeToken) {
		if (routeToken == null || routeToken.isBlank()) {
			throw new InvalidRouteTokenException("routeToken is required");
		}

		try {
			SignedJWT jwt = SignedJWT.parse(routeToken);
			verifyHeader(jwt);
			verifySignature(jwt);
			JWTClaimsSet claims = jwt.getJWTClaimsSet();
			verifyExpiration(claims);
			return metadata(claims);
		} catch (ParseException | JOSEException exception) {
			throw new InvalidRouteTokenException("invalid routeToken", exception);
		}
	}

	private void verifyHeader(SignedJWT jwt) {
		if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())) {
			throw new InvalidRouteTokenException("unsupported routeToken algorithm");
		}
	}

	private void verifySignature(SignedJWT jwt) throws JOSEException {
		String secret = routeTokenProperties.secret();
		if (secret == null || secret.isBlank()) {
			throw new InvalidRouteTokenException("routeToken secret is not configured");
		}

		if (!jwt.verify(new MACVerifier(secret.getBytes(StandardCharsets.UTF_8)))) {
			throw new InvalidRouteTokenException("invalid routeToken signature");
		}
	}

	private void verifyExpiration(JWTClaimsSet claims) {
		Date expirationTime = claims.getExpirationTime();
		if (expirationTime == null) {
			throw new InvalidRouteTokenException("routeToken exp is required");
		}
		Instant now = clock.instant();
		if (!expirationTime.toInstant().isAfter(now)) {
			throw new InvalidRouteTokenException("routeToken expired");
		}
	}

	private RouteTokenMetadata metadata(JWTClaimsSet claims) {
		return new RouteTokenMetadata(
				requiredAction(claims),
				requiredString(claims, "nickname"),
				requiredString(claims, "geId"),
				optionalString(claims, "roomCode")
		);
	}

	private int requiredAction(JWTClaimsSet claims) {
		Object value = claims.getClaim("action");
		if (value instanceof Number number) {
			return number.intValue();
		}
		throw new InvalidRouteTokenException("routeToken action is required");
	}

	private String requiredString(JWTClaimsSet claims, String claimName) {
		String value = optionalString(claims, claimName);
		if (value == null) {
			throw new InvalidRouteTokenException("routeToken " + claimName + " is required");
		}
		return value;
	}

	private String optionalString(JWTClaimsSet claims, String claimName) {
		Object value = claims.getClaim(claimName);
		if (value == null) {
			return null;
		}
		if (value instanceof String text && !text.isBlank()) {
			return text;
		}
		if (value instanceof String) {
			return null;
		}
		throw new InvalidRouteTokenException("routeToken " + claimName + " must be a string");
	}
}
