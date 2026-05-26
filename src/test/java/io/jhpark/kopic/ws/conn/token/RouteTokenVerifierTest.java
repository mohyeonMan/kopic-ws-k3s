package io.jhpark.kopic.ws.conn.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.jhpark.kopic.ws.conn.config.RouteTokenProperties;
import org.junit.jupiter.api.Test;

class RouteTokenVerifierTest {

	private static final String SECRET = "12345678901234567890123456789012";
	private static final String OTHER_SECRET = "abcdefghijklmnopqrstuvwxyz123456";
	private static final Clock FIXED_CLOCK = Clock.fixed(
			Instant.parse("2026-05-26T00:00:00Z"),
			ZoneOffset.UTC
	);

	@Test
	void verifyReturnsRouteMetadataFromValidToken() throws Exception {
		RouteTokenVerifier verifier = verifier(SECRET);
		String token = token(SECRET, JWTClaimsSet.parse("""
				{
				  "action": 0,
				  "nickname": "pobi",
				  "geId": "ge-1",
				  "roomCode": "ABCDEF",
				  "exp": 1779753610
				}
				"""));

		RouteTokenMetadata metadata = verifier.verify(token);

		assertThat(metadata.action()).isZero();
		assertThat(metadata.nickname()).isEqualTo("pobi");
		assertThat(metadata.geId()).isEqualTo("ge-1");
		assertThat(metadata.roomCode()).isEqualTo("ABCDEF");
	}

	@Test
	void verifyAllowsTokenWithoutRoomCode() throws Exception {
		RouteTokenVerifier verifier = verifier(SECRET);
		String token = token(SECRET, new JWTClaimsSet.Builder()
				.claim("action", 1)
				.claim("nickname", "pobi")
				.claim("geId", "ge-1")
				.expirationTime(Date.from(Instant.parse("2026-05-26T00:00:10Z")))
				.build());

		RouteTokenMetadata metadata = verifier.verify(token);

		assertThat(metadata.action()).isEqualTo(1);
		assertThat(metadata.roomCode()).isNull();
	}

	@Test
	void verifyRejectsExpiredToken() throws Exception {
		RouteTokenVerifier verifier = verifier(SECRET);
		String token = token(SECRET, new JWTClaimsSet.Builder()
				.claim("action", 0)
				.claim("nickname", "pobi")
				.claim("geId", "ge-1")
				.expirationTime(Date.from(Instant.parse("2026-05-26T00:00:00Z")))
				.build());

		assertThatThrownBy(() -> verifier.verify(token))
				.isInstanceOf(InvalidRouteTokenException.class)
				.hasMessage("routeToken expired");
	}

	@Test
	void verifyRejectsInvalidSignature() throws Exception {
		RouteTokenVerifier verifier = verifier(SECRET);
		String token = token(OTHER_SECRET, new JWTClaimsSet.Builder()
				.claim("action", 0)
				.claim("nickname", "pobi")
				.claim("geId", "ge-1")
				.expirationTime(Date.from(Instant.parse("2026-05-26T00:00:10Z")))
				.build());

		assertThatThrownBy(() -> verifier.verify(token))
				.isInstanceOf(InvalidRouteTokenException.class)
				.hasMessage("invalid routeToken signature");
	}

	private RouteTokenVerifier verifier(String secret) {
		return new RouteTokenVerifier(new RouteTokenProperties(secret), FIXED_CLOCK);
	}

	private String token(String secret, JWTClaimsSet claims) throws Exception {
		SignedJWT jwt = new SignedJWT(
				new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(),
				claims
		);
		jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
		return jwt.serialize();
	}
}
