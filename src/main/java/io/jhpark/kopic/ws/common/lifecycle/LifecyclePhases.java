package io.jhpark.kopic.ws.common.lifecycle;

import org.springframework.context.SmartLifecycle;

public final class LifecyclePhases {

	public static final int RABBIT_LISTENER = 0;
	public static final int WS_DRAIN = SmartLifecycle.DEFAULT_PHASE - 512;

	private LifecyclePhases() {
	}
}
