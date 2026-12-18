package com.custiva.hub.onboarding.application;

import java.time.Clock;
import java.util.UUID;

import com.custiva.hub.onboarding.domain.Review;
import com.custiva.hub.onboarding.domain.ReviewHistory;
import com.custiva.hub.shared.domain.ConflictException;
import com.custiva.hub.shared.domain.SellerId;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReviewService {

	private final ReviewHistory history;
	private final Clock clock;

	public ReviewService(ReviewHistory history, Clock clock) {
		this.history = history;
		this.clock = clock;
	}

	/** Called by submission inside its transaction with the saved submission or paper check ID. */
	public void start(UUID attempt, SellerId owner, Review.Kind kind) {
		history.append(Review.start(attempt, owner, kind, clock.instant()));
	}

	public Review.Status status(UUID attempt, SellerId seller) {
		return history.current(attempt).status(seller);
	}

	public int claim(UUID attempt, Review.Operator actor) {
		Review current = history.current(attempt);
		Review claimed = current.claim(actor, clock.instant());
		if (claimed.version() != current.version()) {
			history.append(claimed);
		}
		return claimed.version();
	}

	public void decide(UUID attempt, int expectedVersion, Review.Operator actor, Review.Outcome result, String reason) {
		Review current = history.current(attempt);
		if (current.version() != expectedVersion) {
			throw new ConflictException("stale_review", "Reload the current review");
		}
		history.append(current.decide(actor, result, reason, clock.instant()));
	}

}
