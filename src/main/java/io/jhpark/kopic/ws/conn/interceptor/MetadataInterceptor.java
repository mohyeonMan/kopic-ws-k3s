package io.jhpark.kopic.ws.conn.interceptor;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import io.jhpark.kopic.ws.common.metrics.WsMetrics;
import io.jhpark.kopic.ws.common.runtime.WsRuntimeState;
import io.jhpark.kopic.ws.conn.token.InvalidRouteTokenException;
import io.jhpark.kopic.ws.conn.token.RouteTokenVerifier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component  
@RequiredArgsConstructor
public class MetadataInterceptor implements HandshakeInterceptor {
    
    public static final String ATTR_ROOM_CODE = "roomId";
    public static final String ATTR_GE_ID = "geId";
	public static final String ATTR_NICKNAME = "nickname";
	public static final String ATTR_ACTION = "action";

	private final WsMetrics wsMetrics;
	private final RouteTokenVerifier routeTokenVerifier;
	private final WsRuntimeState runtimeState;

    
    @Override
	public boolean beforeHandshake(
		ServerHttpRequest request,
		ServerHttpResponse response,
		WebSocketHandler wsHandler,
		Map<String, Object> attributes
	) {
		if (runtimeState.isDraining()) {
			return reject(response, HttpStatus.SERVICE_UNAVAILABLE, "draining", "ws is draining");
		}

		URI uri = request.getURI();
		var queryParams = UriComponentsBuilder.fromUri(uri).build().getQueryParams();
		try {
			String routeToken = decodeQueryParam(queryParams.getFirst("routeToken"));
			var metadata = routeTokenVerifier.verify(routeToken);

			log.info("ws handshake accepted geId={} roomCode={}", metadata.geId(), metadata.roomCode());
			wsMetrics.increment(
				"kopic_ws_handshake_total",
				"result",
				"accepted",
				"reason",
				"none"
			);
			attributes.put(ATTR_ROOM_CODE, metadata.roomCode());
			attributes.put(ATTR_GE_ID, metadata.geId());
			attributes.put(ATTR_NICKNAME, metadata.nickname());
			attributes.put(ATTR_ACTION, metadata.action());
			return true;
		} catch (InvalidRouteTokenException | IllegalArgumentException e) {
			return reject(response, HttpStatus.UNAUTHORIZED, "invalid_route_token", e.getMessage());
		}
	}

	private String decodeQueryParam(String value) {
		if (value == null) {
			return null;
		}
		try {
			return URLDecoder.decode(value, StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("invalid url encoding: " + value, e);
		}
	}

	private boolean reject(ServerHttpResponse response, HttpStatus status, String reason, String message) {
		log.warn("ws handshake rejected {}: {}", reason, message);
		wsMetrics.increment(
			"kopic_ws_handshake_total",
			"result",
			"rejected",
			"reason",
			reason
		);
		response.setStatusCode(status);
		return false;
	}

    @Override
	public void afterHandshake(
		ServerHttpRequest request,
		ServerHttpResponse response,
		WebSocketHandler wsHandler,
		Exception exception
	) {
	}

}
