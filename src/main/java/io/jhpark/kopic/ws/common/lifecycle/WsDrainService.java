package io.jhpark.kopic.ws.common.lifecycle;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import io.jhpark.kopic.ws.common.config.DrainProperties;
import io.jhpark.kopic.ws.common.metrics.WsMetrics;
import io.jhpark.kopic.ws.common.runtime.WsRuntimeState;
import io.jhpark.kopic.ws.conn.domain.KopicEnvelope;
import io.jhpark.kopic.ws.conn.handler.WsMessageSender;
import io.jhpark.kopic.ws.session.registry.SessionRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class WsDrainService implements SmartLifecycle {

	private final WsRuntimeState runtimeState;
	private final DrainProperties drainProperties;
	private final SessionRegistry sessionRegistry;
	private final WsMessageSender wsMessageSender;
	private final WsMetrics wsMetrics;
	private final ApplicationEventPublisher applicationEventPublisher;
	private final AtomicBoolean running = new AtomicBoolean(false);

	@Override
	public void start() {
		running.set(true);
		log.info("ws drain lifecycle started. phase={}, wsId={}", getPhase(), runtimeState.wsId());
	}

	@Override
	public void stop(Runnable callback) {
		try {
			log.info("ws drain lifecycle stop started. phase={}, wsId={}, status={}",
				getPhase(), runtimeState.wsId(), runtimeState.statusValue());

			boolean transitioned = runtimeState.enterDrain();
			AvailabilityChangeEvent.publish(applicationEventPublisher, this, ReadinessState.REFUSING_TRAFFIC);

			log.info("ws drain lifecycle entered drain. wsId={}, transitioned={}, status={}, activeSessions={}",
				runtimeState.wsId(), transitioned, runtimeState.statusValue(), sessionRegistry.countActiveSessions());

			notifyActiveSessions();

			boolean drained = waitForSessionsToDrain(drainProperties.timeout(), drainProperties.pollInterval());
			if (!drained) {
				log.warn("ws drain timeout reached. wsId={}, activeSessions={}",
					runtimeState.wsId(), sessionRegistry.countActiveSessions());
			}

			running.set(false);
			log.info("ws drain lifecycle stop completed. phase={}, wsId={}, activeSessions={}",
				getPhase(), runtimeState.wsId(), sessionRegistry.countActiveSessions());
		} finally {
			callback.run();
		}
	}

	@Override
	public void stop() {
		stop(() -> {
		});
	}

	@Override
	public boolean isRunning() {
		return running.get();
	}

	@Override
	public int getPhase() {
		return LifecyclePhases.WS_DRAIN;
	}

	@Override
	public boolean isAutoStartup() {
		return true;
	}

	private void notifyActiveSessions() {
		KopicEnvelope drainNotice = new KopicEnvelope(452, null);
		
		int submittedCount = 0;
		for (var session : sessionRegistry.activeSessions()) {
			wsMessageSender.sendMessage(session.getSessionId(), drainNotice);
			submittedCount++;
		}
		wsMetrics.increment(
			"kopic_ws_drain_notice_total",
			submittedCount,
			"result",
			"submitted"
		);
		log.info("ws drain notice submitted. wsId={}, submittedCount={}", runtimeState.wsId(), submittedCount);
	}

	private boolean waitForSessionsToDrain(Duration timeout, Duration pollInterval) {
		Instant deadline = Instant.now().plus(timeout);
		while (sessionRegistry.countActiveSessions() > 0) {
			Instant now = Instant.now();
			if (!now.isBefore(deadline)) {
				return sessionRegistry.countActiveSessions() == 0;
			}
			Duration remaining = Duration.between(now, deadline);
			log.info("ws drain waiting. wsId={}, activeSessions={}, remainingSeconds={}",
				runtimeState.wsId(), sessionRegistry.countActiveSessions(), remaining.toSeconds());
			if (!sleep(min(pollInterval, remaining))) {
				return false;
			}
		}
		return true;
	}

	private boolean sleep(Duration duration) {
		if (duration == null || duration.isZero() || duration.isNegative()) {
			return true;
		}
		try {
			Thread.sleep(duration.toMillis());
			return true;
		} catch (InterruptedException interruptedException) {
			Thread.currentThread().interrupt();
			log.warn("ws drain wait interrupted. wsId={}", runtimeState.wsId());
			return false;
		}
	}

	private Duration min(Duration first, Duration second) {
		if (first.compareTo(second) <= 0) {
			return first;
		}
		return second;
	}
}
