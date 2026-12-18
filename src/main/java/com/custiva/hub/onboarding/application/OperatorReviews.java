package com.custiva.hub.onboarding.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.custiva.hub.onboarding.OnboardingView;
import com.custiva.hub.onboarding.domain.Application;
import com.custiva.hub.onboarding.domain.Review;
import com.custiva.hub.onboarding.domain.Review.Operator;
import com.custiva.hub.onboarding.domain.ReviewHistory;
import com.custiva.hub.onboarding.domain.SellerOnboarding;
import com.custiva.hub.onboarding.domain.SellerOnboardingRepository;
import com.custiva.hub.shared.domain.ConflictException;
import com.custiva.hub.shared.domain.ForbiddenException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OperatorReviews {

	private final ReviewHistory history;
	private final Clock clock;
	private final Rounds rounds;
	private final SellerOnboardingRepository sellers;
	private final ApplicationService applications;

	OperatorReviews(ReviewHistory history, Rounds rounds, SellerOnboardingRepository sellers,
			ApplicationService applications, Clock clock) {
		this.clock = clock;
		this.history = history;
		this.rounds = rounds;
		this.sellers = sellers;
		this.applications = applications;
	}

	public record Page(List<Rounds.Item> data, UUID nextCursor) {
	}

	public record Details(Rounds.Item review, OnboardingView registration, List<Rounds.Decision> history) {
	}

	public Page queue(Operator actor, UUID cursor) {
		if (!actor.decisions().contains(Review.Kind.APPLICATION)) {
			throw new ForbiddenException();
		}
		var items = rounds.pending(cursor);
		return items.size() > 25 ? new Page(items.subList(0, 25), items.get(24).id()) : new Page(items, null);
	}

	public Rounds.Item claim(UUID id, Operator actor) {
		lock(id);
		Review current = history.current(id);
		Review claimed = current.claim(actor, clock.instant());
		if (claimed.version() != current.version()) {
			history.append(claimed);
		}
		return item(claimed);
	}

	private Rounds.Item item(Review review) {
		var round = rounds.get(review.id());
		return new Rounds.Item(review.id(), review.kind(), review.version(), round.queuedAt(), round.targetAt(), true);
	}

	public Details details(UUID id, Operator actor) {
		var draft = lock(id);
		var review = history.current(id);
		review.requireClaim(actor);
		return new Details(item(review), OnboardingViews.of(draft), rounds.history(review.owner()));
	}

	public byte[] evidence(UUID id, Operator actor, Application.Side side) {
		var draft = lock(id);
		history.current(id).requireEvidenceAccess(actor);
		byte[] result = applications.read(draft.application().image(side));
		System.getLogger(getClass().getName()).log(System.Logger.Level.INFO,
				"Operator {0} read {1} for review {2}", actor.id(), side, id);
		return result;
	}

	private SellerOnboarding lock(UUID id) {
		var owner = history.current(id).owner();
		var draft = sellers.lock(owner).orElseThrow(OperatorReviews::stale);
		if (!id.equals(draft.application().attempt())) {
			throw stale();
		}
		return draft;
	}

	private static ConflictException stale() {
		return new ConflictException("STALE_REVIEW", "This review is no longer current.");
	}

}
