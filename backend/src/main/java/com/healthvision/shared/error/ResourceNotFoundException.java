package com.healthvision.shared.error;

public class ResourceNotFoundException extends ApiException {

	public ResourceNotFoundException(String message) {
		super(ErrorCode.RESOURCE_NOT_FOUND, message);
	}
}
