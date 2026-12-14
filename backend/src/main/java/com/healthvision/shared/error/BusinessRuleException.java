package com.healthvision.shared.error;

public class BusinessRuleException extends ApiException {

	public BusinessRuleException(String message) {
		super(ErrorCode.BUSINESS_RULE_VIOLATION, message);
	}
}
