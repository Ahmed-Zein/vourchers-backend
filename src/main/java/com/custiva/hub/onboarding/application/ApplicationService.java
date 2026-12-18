package com.custiva.hub.onboarding.application;

import java.io.IOException;
import java.time.Clock;
import java.util.Optional;

import com.custiva.hub.legal.TermsConsent;
import com.custiva.hub.onboarding.application.EvidenceStore.Reference;
import com.custiva.hub.onboarding.domain.Application;
import com.custiva.hub.onboarding.domain.Application.Image;
import com.custiva.hub.onboarding.domain.Application.Side;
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
	private final Clock clock;

	ApplicationService(SellerOnboardingRepository drafts, Optional<EvidenceStore> storage, TermsConsent consent,
			ReviewService reviews, Rounds rounds, Clock clock) {
		this.drafts = drafts;
		this.storage = storage;
		this.consent = consent;
		this.reviews = reviews;
		this.rounds = rounds;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public Application current(SellerId seller) {
		var draft = drafts.find(seller).orElseThrow(ApplicationService::notReady);
		if (!draft.application().submitted()) {
			draft.requireDocuments();
		}
		return draft.application();
	}

	public byte[] preview(SellerId seller, Side side) {
		var draft = locked(seller);
		draft.requireDocuments();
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

	public Application replace(SellerId seller, Side side, int version, byte[] bytes) {
		var draft = locked(seller);
		draft.requireDocuments();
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
			draft.replaceImage(side, new Image(saved.id(), saved.keyVersion()));
			drafts.save(draft);
			return current(seller);
		}
		catch (IOException failure) {
			throw unavailable();
		}
	}

	public Application submit(SellerId seller, int version, String key) {
		var draft = locked(seller);
		Application current = draft.application();
		if (current.submitted()) {
			if (key.equals(current.submissionKey()) && version == current.version() - 1) {
				return current;
			}
			throw new ConflictException("ONBOARDING_LOCKED", "Already submitted. Check application status.");
		}
		draft.requireDocuments();
		checkVersion(current, version);
		consent.checkConsent(seller, null, null);
		var now = clock.instant();
		draft.submit(key, now);
		rounds.add(seller, new Rounds.Round(current.id(), now, now, null, false, version, null), "submit", key);
		drafts.save(draft);
		reviews.start(current.id(), seller, Review.Kind.APPLICATION);
		return current(seller);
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
