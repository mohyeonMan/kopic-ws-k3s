package io.jhpark.kopic.ws.conn.token;

public record RouteTokenMetadata(
		int action,
		String nickname,
		String geId,
		String roomCode
) {
}
