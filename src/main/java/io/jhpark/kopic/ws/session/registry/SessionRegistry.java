package io.jhpark.kopic.ws.session.registry;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import io.jhpark.kopic.ws.session.domain.WsSession;

public interface SessionRegistry {

	Optional<WsSession> findBySessionId(String sessionId);

	void save(WsSession session);

	Optional<WsSession> touch(String webSocketSessionId, Instant touchedAt);

	Optional<WsSession> setRoomId(String sessionId, String roomId);

	List<WsSession> activeSessions();

	void remove(String sessionId);

	int countActiveSessions();

	int countSessionsInRoom();

}
