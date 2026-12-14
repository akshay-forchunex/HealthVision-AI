package com.healthvision.shared.error;

public class ConflictException extends ApiException {

	public ConflictException(String message) {
		super(ErrorCode.CONFLICT, message);
	}
}
