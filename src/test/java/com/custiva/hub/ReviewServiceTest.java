package com.custiva.hub;

import java.util.Set;
import java.util.UUID;

import com.custiva.hub.onboarding.application.ReviewService;
import com.custiva.hub.onboarding.domain.Review;
import com.custiva.hub.onboarding.domain.ReviewHistory;
import com.custiva.hub.shared.domain.ConflictException;
import com.custiva.hub.shared.domain.ForbiddenException;
import com.custiva.hub.shared.domain.SellerId;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import static com.custiva.hub.onboarding.domain.Review.Kind.APPLICATION;
import static com.custiva.hub.onboarding.domain.Review.Kind.PAPER_SIGNATURE;
import static com.custiva.hub.onboarding.domain.Review.Outcome.APPROVED;
import static com.custiva.hub.onboarding.domain.Review.Outcome.COPY_REJECTED;
import static com.custiva.hub.onboarding.domain.Review.Outcome.FIXES_NEEDED;
import static com.custiva.hub.onboarding.domain.Review.Outcome.PENDING;
import static com.custiva.hub.onboarding.domain.Review.Outcome.REJECTED;
import static com.custiva.hub.onboarding.domain.Review.Outcome.SIGNED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ApiTest
class ReviewServiceTest {

	@Autowired
	ReviewService reviews;
	@Autowired
	ReviewHistory history;
	@Autowired
	JdbcClient jdbc;

	private final SellerId seller = SellerId.newId();
	private final UUID attempt = UUID.randomUUID();
	private final Review.Operator reviewer = new Review.Operator(UUID.randomUUID(), Set.of(APPLICATION), true);

	@Test
	void retainsOneDecisionAndSeparatePaperOutcome() {
		reviews.start(attempt, seller, APPLICATION);
		assertThat(reviews.status(attempt, seller).outcome()).isEqualTo(PENDING);
		assertThatThrownBy(() -> reviews.status(attempt, SellerId.newId())).isInstanceOf(ForbiddenException.class);
		int version = reviews.claim(attempt, reviewer);
		assertThat(reviews.claim(attempt, reviewer)).isEqualTo(version);
		Review claimed = history.current(attempt);
		assertThatThrownBy(() -> reviews.decide(attempt, version, reviewer, SIGNED, "Wrong kind"))
			.isInstanceOf(ConflictException.class);
		reviews.decide(attempt, version, reviewer, APPROVED, "Verified");
		assertThatThrownBy(() -> reviews.decide(attempt, version, reviewer, REJECTED, "Stale"))
			.isInstanceOf(ConflictException.class);
		assertThatThrownBy(() -> history.append(claimed.decide(reviewer, REJECTED, "Concurrent", claimed.at())))
			.isInstanceOf(ConflictException.class);
		assertThat(jdbc.sql("select count(*) from review_history where attempt = ?").param(attempt)
			.query(Integer.class).single()).isEqualTo(3);

		UUID paper = UUID.randomUUID();
		reviews.start(paper, seller, PAPER_SIGNATURE);
		assertThatThrownBy(() -> reviews.claim(paper, reviewer)).isInstanceOf(ForbiddenException.class);
		var signer = new Review.Operator(UUID.randomUUID(), Set.of(PAPER_SIGNATURE), false);
		int paperVersion = reviews.claim(paper, signer);
		reviews.decide(paper, paperVersion, signer, COPY_REJECTED, "Missing page");
		assertThat(reviews.status(paper, seller).reason()).isEqualTo("Missing page");
		assertThat(reviews.status(attempt, seller).outcome()).isEqualTo(APPROVED);
	}

	@Test
	void requiresClaimAndSeparateEvidencePermission() {
		reviews.start(attempt, seller, APPLICATION);
		var self = new Review.Operator(seller.value(), Set.of(APPLICATION), true);
		assertThatThrownBy(() -> reviews.claim(attempt, self)).isInstanceOf(ForbiddenException.class);
		assertThatThrownBy(() -> reviews.decide(attempt, 1, reviewer, APPROVED, "Unclaimed"))
			.isInstanceOf(ForbiddenException.class);
		int version = reviews.claim(attempt, reviewer);
		var other = new Review.Operator(UUID.randomUUID(), Set.of(APPLICATION), true);
		assertThatThrownBy(() -> reviews.claim(attempt, other)).isInstanceOf(ConflictException.class);
		var noAccess = new Review.Operator(reviewer.id(), Set.of(APPLICATION), false);
		var revoked = new Review.Operator(reviewer.id(), Set.of(), true);
		Review review = history.current(attempt);
		assertThatThrownBy(() -> review.requireEvidenceAccess(revoked)).isInstanceOf(ForbiddenException.class);
		assertThatThrownBy(() -> reviews.decide(attempt, version, revoked, APPROVED, "Revoked"))
			.isInstanceOf(ForbiddenException.class);
		review.requireEvidenceAccess(reviewer);
		assertThatThrownBy(() -> review.requireEvidenceAccess(noAccess)).isInstanceOf(ForbiddenException.class);
		assertThatThrownBy(() -> review.requireEvidenceAccess(other)).isInstanceOf(ForbiddenException.class);
		reviews.decide(attempt, version, reviewer, FIXES_NEEDED, "Replace front");
		assertThatThrownBy(() -> history.current(attempt).requireEvidenceAccess(reviewer))
			.isInstanceOf(ForbiddenException.class);
	}

}
