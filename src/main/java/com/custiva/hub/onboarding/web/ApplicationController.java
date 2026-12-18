package com.custiva.hub.onboarding.web;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.custiva.hub.onboarding.application.ApplicationService;
import com.custiva.hub.onboarding.domain.Application;
import com.custiva.hub.onboarding.domain.Application.Side;
import com.custiva.hub.shared.domain.InvalidFieldException;
import com.custiva.hub.shared.domain.SellerId;
import com.custiva.hub.shared.web.Problems;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/seller/application")
class ApplicationController {

	private final ApplicationService applications;
	private final IdImageValidator images;

	ApplicationController(ApplicationService applications, IdImageValidator images) {
		this.applications = applications;
		this.images = images;
	}

	record State(UUID id, int version, String status, List<String> presentSides, Instant submittedAt,
			Instant targetAt, String nextAction) {
	}

	@GetMapping
	ResponseEntity<State> current(@AuthenticationPrincipal Jwt token) {
		return response(applications.current(SellerId.of(token.getSubject())), HttpStatus.OK);
	}

	@GetMapping("/id-images/{side}")
	ResponseEntity<byte[]> preview(@AuthenticationPrincipal Jwt token, @PathVariable Side side) {
		byte[] image = applications.preview(SellerId.of(token.getSubject()), side);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.contentType(image[0] == (byte) 0xff ? MediaType.IMAGE_JPEG : MediaType.IMAGE_PNG).body(image);
	}

	@PutMapping(path = "/id-images/{side}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ResponseEntity<State> replace(@AuthenticationPrincipal Jwt token, @PathVariable Side side,
			@RequestHeader(name = "If-Match", required = false) String tag,
			@RequestPart(name = "file", required = false) MultipartFile file) throws IOException {
		return response(applications.replace(SellerId.of(token.getSubject()), side, version(tag), images.read(file)),
				HttpStatus.OK);
	}

	@PostMapping("/submissions")
	ResponseEntity<State> submit(@AuthenticationPrincipal Jwt token,
			@RequestHeader(name = "If-Match", required = false) String tag,
			@RequestHeader(name = "Idempotency-Key", required = false) String key) {
		if (key == null || key.isBlank() || key.length() > 128) {
			throw new InvalidFieldException("Idempotency-Key", "INVALID", "Supply a key of 1 to 128 characters.");
		}
		return response(applications.submit(SellerId.of(token.getSubject()), version(tag), key), HttpStatus.CREATED);
	}

	private static ResponseEntity<State> response(Application app, HttpStatus status) {
		List<String> sides = new ArrayList<>();
		if (app.front() != null) {
			sides.add("front");
		}
		if (app.back() != null) {
			sides.add("back");
		}
		String action = app.submitted() ? "check_status"
				: app.front() == null ? "upload_front" : app.back() == null ? "upload_back" : "confirm";
		State state = new State(app.id(), app.version(), app.submitted() ? "under_review" : "draft",
				sides, app.submittedAt(), null, action);
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
			.eTag("\"" + app.version() + "\"").body(state);
	}

	private static int version(String tag) {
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
		return Problems.of(HttpStatus.PRECONDITION_FAILED, "STALE_VERSION", "Reload the application.");
	}

	@ExceptionHandler(IdImageValidator.ImageError.class)
	ProblemDetail invalidImage(IdImageValidator.ImageError error) {
		return Problems.of(error.status, error.status.name(), error.getMessage());
	}

}
