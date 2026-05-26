package io.jhpark.kopic.ws.conn.token;

public class InvalidRouteTokenException extends RuntimeException {

	public InvalidRouteTokenException(String message) {
		super(message);
	}

	public InvalidRouteTokenException(String message, Throwable cause) {
		super(message, cause);
	}
}
