package com.custiva.hub.onboarding.web;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.custiva.hub.onboarding.application.OperatorReviews;
import com.custiva.hub.onboarding.application.Rounds;
import com.custiva.hub.onboarding.domain.Application;
import com.custiva.hub.onboarding.domain.Correction;
import com.custiva.hub.onboarding.domain.Review;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import com.custiva.hub.shared.domain.InvalidFieldException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Profile("local")
@RestController
@RequestMapping("/operator/reviews")
class OperatorController {

	private final OperatorReviews reviews;
	private final boolean evidence;

	OperatorController(OperatorReviews reviews, @Value("${custiva.operator.evidence:true}") boolean evidence) {
		this.reviews = reviews;
		this.evidence = evidence;
	}

	private Review.Operator actor(Jwt jwt) {
		return new Review.Operator(UUID.fromString(jwt.getSubject()), Set.of(Review.Kind.APPLICATION), evidence);
	}

	@GetMapping
	OperatorReviews.Page queue(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) UUID cursor,
			@RequestParam(defaultValue = "application") String kind) {
		if (!kind.equals("application")) {
			throw new InvalidFieldException("kind", "INVALID", "Only application reviews are available.");
		}
		return reviews.queue(actor(jwt), cursor);
	}

	@PutMapping("/{id}/claim")
	ResponseEntity<Rounds.Item> claim(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
		var item = reviews.claim(id, actor(jwt));
		return ResponseEntity.ok().eTag("\"" + item.version() + "\"").body(item);
	}

	@GetMapping("/{id}")
	ResponseEntity<OperatorReviews.Details> details(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
		var details = reviews.details(id, actor(jwt));
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.eTag("\"" + details.review().version() + "\"").body(details);
	}

	record Fix(@NotBlank String target, @NotBlank String reason) {
	}

	record Verdict(@NotNull Review.Outcome outcome, @NotBlank String reason, List<@NotNull @Valid Fix> corrections) {
	}

	@PostMapping("/{id}/decisions")
	ResponseEntity<Rounds.Decision> decide(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt,
			@RequestHeader(name = "If-Match", required = false) String tag,
			@RequestHeader(name = "Idempotency-Key", required = false) String key,
			@Valid @RequestBody Verdict verdict) {
		List<Correction> fixes = verdict.corrections() == null ? List.of() : verdict.corrections().stream()
			.map(f -> new Correction(f.target(), f.reason().strip(), false)).toList();
		int expected = RequestConditions.version(tag);
		var receipt = reviews.decide(id, actor(jwt), expected, RequestConditions.requestKey(key), verdict.outcome(), verdict.reason(), fixes);
		return ResponseEntity.status(HttpStatus.CREATED).eTag("\"" + (expected + 1) + "\"").body(receipt);
	}

	@GetMapping("/{id}/evidence/{item}")
	ResponseEntity<byte[]> evidence(@PathVariable UUID id, @PathVariable Application.Side item,
			@AuthenticationPrincipal Jwt jwt) {
		byte[] image = reviews.evidence(id, actor(jwt), item);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.contentType(image[0] == (byte) 0xff ? MediaType.IMAGE_JPEG : MediaType.IMAGE_PNG).body(image);
	}

}
