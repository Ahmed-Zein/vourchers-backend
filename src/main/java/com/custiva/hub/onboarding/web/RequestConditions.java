package com.custiva.hub.onboarding.web;

import com.custiva.hub.onboarding.application.ApplicationService;
import com.custiva.hub.shared.domain.InvalidFieldException;
import com.custiva.hub.shared.web.Problems;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;

@org.springframework.core.annotation.Order(0)
@org.springframework.web.bind.annotation.RestControllerAdvice(basePackageClasses = ApplicationController.class)
class RequestConditions {

	static String requestKey(String value) {
		if (value == null || value.isBlank() || value.length() > 128) {
			throw new InvalidFieldException("Idempotency-Key", "INVALID", "Supply a key of 1 to 128 characters.");
		}
		return value;
	}

	static int version(String tag) {
		if (tag == null) {
			throw new MissingVersion();
		}
		if (!tag.matches("\"[0-9]{1,9}\"")) {
			throw new ApplicationService.StaleVersion();
		}
		return Integer.parseInt(tag.substring(1, tag.length() - 1));
	}

	private static class MissingVersion extends RuntimeException {
	}

	@ExceptionHandler(MissingVersion.class)
	ProblemDetail missingVersion() {
		return Problems.of(HttpStatus.PRECONDITION_REQUIRED, "MISSING_VERSION", "Supply If-Match.");
	}

	@ExceptionHandler(ApplicationService.StaleVersion.class)
	ProblemDetail stale() {
		return Problems.of(HttpStatus.PRECONDITION_FAILED, "STALE_VERSION", "Reload the latest record.");
	}

}
