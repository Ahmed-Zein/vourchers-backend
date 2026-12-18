package com.custiva.hub.onboarding.application;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.Optional;

import com.custiva.hub.legal.TermsConsent;
import com.custiva.hub.onboarding.application.EvidenceStore.Reference;
import com.custiva.hub.onboarding.domain.Application;
import com.custiva.hub.onboarding.domain.Application.Image;
import com.custiva.hub.onboarding.domain.Application.Side;
import com.custiva.hub.onboarding.domain.Correction;
import com.custiva.hub.onboarding.domain.ShopDetails;
import com.custiva.hub.onboarding.domain.ReviewHistory;
import com.custiva.hub.onboarding.domain.Review;
import com.custiva.hub.onboarding.domain.SellerOnboarding;
import com.custiva.hub.onboarding.domain.SellerOnboardingRepository;
import com.custiva.hub.shared.domain.ConflictException;
import com.custiva.hub.shared.domain.NotFoundException;
import com.custiva.hub.shared.domain.SellerId;
import com.custiva.hub.shared.domain.UnavailableException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional
public class ApplicationService {

	private final SellerOnboardingRepository drafts;
	private final Optional<EvidenceStore> storage;
	private final TermsConsent consent;
	private final ReviewService reviews;
	private final Rounds rounds;
	private final ReviewHistory history;
	private final Clock clock;

	ApplicationService(SellerOnboardingRepository drafts, Optional<EvidenceStore> storage, TermsConsent consent,
			ReviewService reviews, Rounds rounds, ReviewHistory history, Clock clock) {
		this.history = history;
		this.drafts = drafts;
		this.storage = storage;
		this.consent = consent;
		this.reviews = reviews;
		this.rounds = rounds;
		this.clock = clock;
	}

	public record State(UUID id, int version, String status, List<String> presentSides, Instant submittedAt,
			Instant targetAt, String nextAction, List<Correction> corrections, String reason, String rejectionReason,
			Instant reviewRequestUntil, boolean canRequestReview, List<String> eligibleCategories) {
	}

	public State current(SellerId seller) {
		var draft = locked(seller);
		var app = draft.application();
		if (!app.submitted()) {
			draft.requireDocuments();
			List<String> sides = new ArrayList<>();
			if (app.front() != null) {
				sides.add("front");
			}
			if (app.back() != null) {
				sides.add("back");
			}
			String action = app.front() == null ? "upload_front" : app.back() == null ? "upload_back" : "confirm";
			return new State(app.id(), app.version(), "draft", sides, null, null, action, List.of(), null, null,
					null, false, List.of());
		}
		var round = rounds.get(app.attempt());
		if (app.outcome() == Review.Outcome.PENDING) {
			return receipt(app.id(), round);
		}
		var review = history.current(app.attempt());
		var fixes = rounds.corrections(app.attempt());
		var until = Application.deadline(review, round.secondUsed());
		String action = !fixes.isEmpty() && fixes.stream().allMatch(Correction::addressed)
				? "resubmit" : app.nextAction();
		List<String> categories = app.outcome() == Review.Outcome.APPROVED ? switch (draft.shopDetails()) {
			case ShopDetails.Market m -> m.sectors();
			case ShopDetails.Education e -> e.subjects();
			case ShopDetails.Workshop w -> w.fields();
		} : List.of();
		return new State(app.id(), app.version(), app.outcome().name().toLowerCase(Locale.ROOT),
				List.of("front", "back"), app.submittedAt(), null, action, fixes, review.reason(),
				app.outcome() == Review.Outcome.REJECTED ? review.reason() : null, until,
				until != null && clock.instant().isBefore(until), categories);
	}

	private State receipt(UUID id, Rounds.Round round) {
		return new State(id, round.requestVersion() + 1, "under_review", List.of("front", "back"),
				round.submittedAt(), round.targetAt(), "check_status", List.of(), null, null, null, false, List.of());
	}

	private List<Correction> requireSide(SellerOnboarding draft, Side side) {
		var app = draft.application();
		if (!app.submitted()) {
			draft.requireDocuments();
			return List.of();
		}
		var fixes = rounds.corrections(app.attempt());
		app.requireCorrection(side.name().toLowerCase(Locale.ROOT), fixes);
		return fixes;
	}

	public byte[] preview(SellerId seller, Side side) {
		var draft = locked(seller);
		requireSide(draft, side);
		Image image = draft.application().image(side);
		if (image == null) {
			throw new NotFoundException("NOT_FOUND", "Upload this side first.");
		}
		return read(image);
	}

	byte[] read(Image image) {
		try {
			return storage.orElseThrow(ApplicationService::unavailable).read(reference(image));
		}
		catch (IOException failure) {
			throw unavailable();
		}
	}

	public State replace(SellerId seller, Side side, int version, byte[] bytes) {
		var draft = locked(seller);
		var fixes = requireSide(draft, side);
		checkVersion(draft.application(), version);
		EvidenceStore store = storage.orElseThrow(ApplicationService::unavailable);
		Image old = draft.application().image(side);
		try {
			Reference saved = store.save(bytes);
			// A rollback must preserve the old image. Never delete either file on an unknown outcome.
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int result) {
					try {
						if (result == STATUS_COMMITTED && old != null) {
							store.delete(reference(old));
						}
						else if (result == STATUS_ROLLED_BACK) {
							store.delete(saved);
						}
					}
					catch (IOException ex) {
						System.getLogger(ApplicationService.class.getName())
							.log(System.Logger.Level.WARNING, "Encrypted image cleanup failed");
					}
				}
			});
			draft.replaceImage(side, new Image(saved.id(), saved.keyVersion()), fixes);
			if (draft.application().submitted()) {
				rounds.address(draft.application().attempt(), side.name().toLowerCase(Locale.ROOT));
			}
			drafts.save(draft);
			return current(seller);
		}
		catch (IOException failure) {
			throw unavailable();
		}
	}

	public State correctRegister(SellerId seller, int version, String number) {
		var draft = locked(seller);
		var app = draft.application();
		checkVersion(app, version);
		appRequireSubmitted(app);
		draft.correctRegister(number, rounds.corrections(app.attempt()));
		rounds.address(app.attempt(), Correction.REGISTER);
		drafts.save(draft);
		return current(seller);
	}

	private static void appRequireSubmitted(Application app) {
		if (!app.submitted()) {
			throw notReady();
		}
	}

	public State submit(SellerId seller, int version, String key, boolean reconsider) {
		var draft = locked(seller);
		var app = draft.application();
		String operation = reconsider ? "reconsider" : "submit";
		var existing = rounds.receipt(seller, operation, key);
		if (existing.isPresent()) {
			if (version != existing.get().requestVersion()) {
				throw new ConflictException("KEY_REUSED", "The original request used another version.");
			}
			return receipt(app.id(), existing.get());
		}
		if (app.outcome() == Review.Outcome.PENDING) {
			throw new ConflictException("ONBOARDING_LOCKED", "Already submitted. Check application status.");
		}
		checkVersion(app, version);
		Instant now = clock.instant();
		Rounds.Round next;
		if (app.submitted()) {
			var prior = rounds.get(app.attempt());
			var attempt = UUID.randomUUID();
			draft.reopen(attempt, key, now, reconsider, history.current(app.attempt()), prior.secondUsed(),
					rounds.corrections(app.attempt()));
			next = new Rounds.Round(attempt, reconsider ? now : prior.queuedAt(), now,
					reconsider ? null : now.plus(Duration.ofHours(24)), reconsider || prior.secondUsed(), version, null);
		}
		else {
			if (reconsider) {
				throw notReady();
			}
			draft.submit(key, now);
			next = new Rounds.Round(app.id(), now, now, null, false, version, null);
		}
		if (!reconsider) {
			consent.checkConsent(seller, null, null);
		}
		rounds.add(seller, next, operation, key);
		drafts.save(draft);
		reviews.start(next.attempt(), seller, Review.Kind.APPLICATION);
		return receipt(app.id(), next);
	}

	private SellerOnboarding locked(SellerId seller) {
		return drafts.lock(seller).orElseThrow(ApplicationService::notReady);
	}

	private static Reference reference(Image image) {
		return new Reference(image.id(), image.keyVersion());
	}

	public static class StaleVersion extends RuntimeException {
	}

	private static void checkVersion(Application current, int expected) {
		if (current.version() != expected) {
			throw new StaleVersion();
		}
	}

	private static ConflictException notReady() {
		return new ConflictException("STEP_NOT_AVAILABLE", "Finish registration details first.");
	}

	private static UnavailableException unavailable() {
		return new UnavailableException("STORAGE_UNAVAILABLE", "Image storage is unavailable. Retry later.");
	}

}
