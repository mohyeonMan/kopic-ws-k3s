package io.jhpark.kopic.ws.common.runtime;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class WsRuntimeState {

	private final String wsId;
	private final AtomicReference<WsStatus> status = new AtomicReference<>(WsStatus.ACTIVE);

	public WsRuntimeState(@Value("${kopic.node-id:ws-local}") String wsId) {
		this.wsId = normalizeWsId(wsId);
	}

	public String wsId() {
		return wsId;
	}

	public WsStatus status() {
		return status.get();
	}

	public String statusValue() {
		return status().name();
	}

	public boolean isActive() {
		return status() == WsStatus.ACTIVE;
	}

	public boolean isDraining() {
		return status() == WsStatus.DRAIN;
	}

	public boolean enterDrain() {
		return status.compareAndSet(WsStatus.ACTIVE, WsStatus.DRAIN);
	}

	private String normalizeWsId(String value) {
		return value == null || value.isBlank() ? "ws-local" : value.trim();
	}
}
