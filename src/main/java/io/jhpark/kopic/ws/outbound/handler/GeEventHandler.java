package io.jhpark.kopic.ws.outbound.handler;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.jhpark.kopic.ws.common.metrics.WsMetrics;
import io.jhpark.kopic.ws.conn.domain.KopicEnvelope;
import io.jhpark.kopic.ws.conn.handler.WsMessageSender;
import io.jhpark.kopic.ws.outbound.dto.GeEvent;
import io.jhpark.kopic.ws.session.registry.SessionRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class GeEventHandler {

	private static final int ROOM_CLOSED_CLOSE_CODE = 4001;
	private static final String CLOSE_REASON_PREFIX = "ROOM_CLOSED:";
	private static final String UNKNOWN_CLOSE_REASON = "UNKNOWN";
	private static final int MAX_ROOM_CLOSE_REASON_LENGTH = 80;

	private final SessionRegistry sessionRegistry;
	private final WsMessageSender wsMessageSender;
	private final WsMetrics wsMetrics;

	public void handle(GeEvent event) {
		if (event == null) {
			wsMetrics.increment(
				"kopic_ws_ge_inbound_rejected_total",
				"reason",
				"missing_event"
			);
			return;
		}
		if (isBlank(event.targetSessionId())) {
			wsMetrics.increment(
				"kopic_ws_ge_inbound_rejected_total",
				"reason",
				"missing_target_session_id"
			);
			return;
		}
		if (event.envelope() == null) {
			log.warn("Dropping event with null envelope: {}", event);
			wsMetrics.increment(
				"kopic_ws_ge_inbound_rejected_total",
				"reason",
				"missing_envelope"
			);
			return;
		}

		switch (event.envelope().e()) {
			case 304 -> handleJoinAccepted(event);
			case 451 -> handleRoomClosed(event);
			default -> handleDefault(event);
		}
	}

	private void handleJoinAccepted(GeEvent event) {
		JsonNode payload = event.envelope().p();
		String roomId = payload == null || payload.isNull() ? null : payload.path("rid").asText(null);
		if (roomId == null || roomId.isBlank()) {
			log.warn("304 event missing rid for targetSessionId={}", event.targetSessionId());
			wsMetrics.increment(
				"kopic_ws_ge_inbound_rejected_total",
				"reason",
				"missing_room_id_on_join_accepted"
			);
		} else {
			String resolvedRoomId = roomId;
			sessionRegistry.setRoomId(event.targetSessionId(), resolvedRoomId)
				.ifPresentOrElse(
					session -> log.info("Registered roomId={} for sessionId={}", resolvedRoomId, session.getSessionId()),
					() -> {
						log.warn("Cannot register roomId, unknown targetSessionId={}", event.targetSessionId());
						wsMetrics.increment(
							"kopic_ws_ge_inbound_rejected_total",
							"reason",
							"unknown_target_session"
						);
					}
				);
		}
		wsMessageSender.sendMessage(event.targetSessionId(), removeRid(event.envelope()));
	}

	private void handleRoomClosed(GeEvent event) {
		sessionRegistry.findBySessionId(event.targetSessionId())
			.ifPresentOrElse(
				wsSession -> {
					String previousRoomId = wsSession.getRoomId();
					wsSession.setRoomId(null);
					if (wsSession.getSession() == null || !wsSession.getSession().isOpen()) {
						wsMetrics.increment(
							"kopic_ws_to_client_close_failures_total",
							"reason",
							"session_closed"
						);
						log.warn("Cannot close room closed session because socket is closed: {}", event.targetSessionId());
						return;
					}
					try {
						String closeReason = CLOSE_REASON_PREFIX + roomCloseReason(event.envelope().p());
						wsSession.getSession().close(new CloseStatus(ROOM_CLOSED_CLOSE_CODE, closeReason));
						wsMetrics.increment(
							"kopic_ws_connection_total",
							"event",
							"room_closed_close_requested"
						);
						log.debug("Requested room closed socket close. targetSessionId={} reason={}",
							event.targetSessionId(), closeReason);
					} catch (Exception e) {
						wsMetrics.increment(
							"kopic_ws_to_client_close_failures_total",
							"reason",
							"close_exception"
						);
						log.error("Failed to close room closed session: {}", event.targetSessionId(), e);
						wsSession.setRoomId(previousRoomId);
					}
				},
				() -> {
					wsMetrics.increment(
						"kopic_ws_ge_inbound_rejected_total",
						"reason",
						"unknown_target_session"
					);
					log.warn("Cannot close room closed session, unknown targetSessionId={}", event.targetSessionId());
				}
			);
	}

	private void handleDefault(GeEvent event) {
		log.debug(
			"Handling default outbound event e={} targetSessionId={}",
			event.envelope().e(),
			event.targetSessionId()
		);
		wsMessageSender.sendMessage(event.targetSessionId(), event.envelope());
	}

	private KopicEnvelope removeRid(KopicEnvelope envelope) {
		JsonNode payload = envelope.p();
		if (!(payload instanceof ObjectNode objectPayload)) {
			return envelope;
		}

		ObjectNode copiedPayload = objectPayload.deepCopy();
		copiedPayload.remove("rid");
		return new KopicEnvelope(envelope.e(), copiedPayload);
	}

	private String roomCloseReason(JsonNode payload) {
		String reason = payload == null || payload.isNull() ? null : payload.path("r").asText(null);
		if (reason == null || reason.isBlank()) {
			return UNKNOWN_CLOSE_REASON;
		}
		String trimmedReason = reason.trim();
		if (trimmedReason.length() <= MAX_ROOM_CLOSE_REASON_LENGTH) {
			return trimmedReason;
		}
		return trimmedReason.substring(0, MAX_ROOM_CLOSE_REASON_LENGTH);
	}

	private boolean isBlank(String value) {
		return value == null || value.isBlank();
	}
}
