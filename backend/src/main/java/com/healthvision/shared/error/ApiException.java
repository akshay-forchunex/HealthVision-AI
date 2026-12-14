package com.healthvision.shared.error;

/**
 * Base class for expected failures. The message is returned to the client,
 * so it must never contain patient data or internal details.
 */
public abstract class ApiException extends RuntimeException {

	private final ErrorCode code;

	protected ApiException(ErrorCode code, String message) {
		super(message);
		this.code = code;
	}

	public ErrorCode code() {
		return code;
	}
}
