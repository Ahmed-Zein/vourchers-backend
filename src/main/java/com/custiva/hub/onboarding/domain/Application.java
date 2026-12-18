package com.custiva.hub.onboarding.domain;

import java.time.Instant;
import java.util.UUID;

import com.custiva.hub.shared.domain.ConflictException;
import com.custiva.hub.shared.domain.InvalidFieldException;

/** A10 draft and its single A11 submission. Version follows the entire registration. */
public record Application(UUID id, int version, Image front, Image back, Instant submittedAt, String submissionKey,
		UUID attempt, Review.Outcome outcome) {

	public enum Side {
		FRONT, BACK
	}

	public record Image(UUID id, int keyVersion) {
	}

	public static Application draft() {
		return new Application(UUID.randomUUID(), 0, null, null, null, null, null, null);
	}

	public boolean submitted() {
		return submittedAt != null;
	}

	public void requireEditable() {
		if (submitted()) {
			throw new ConflictException("ONBOARDING_LOCKED", "The application has already been submitted.");
		}
	}

	public Image image(Side side) {
		return switch (side) {
			case FRONT -> front;
			case BACK -> back;
		};
	}

	public Application replace(Side side, Image image) {
		requireEditable();
		return new Application(id, version, side == Side.FRONT ? image : front, side == Side.BACK ? image : back,
				null, null, null, null);
	}

	public Application submit(String key, Instant now) {
		requireEditable();
		if (front == null || back == null) {
			throw new InvalidFieldException(front == null ? "front" : "back", "REQUIRED", "Upload both ID images.");
		}
		return new Application(id, version, front, back, now, key, id, Review.Outcome.PENDING);
	}

}
