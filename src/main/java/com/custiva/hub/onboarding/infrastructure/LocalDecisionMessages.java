package com.custiva.hub.onboarding.infrastructure;

import com.custiva.hub.onboarding.application.Rounds;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Profile("local")
class LocalDecisionMessages {

	@TransactionalEventListener
	void afterCommit(Rounds.Decision decision) {
		System.getLogger(getClass().getName()).log(System.Logger.Level.INFO,
				"Local decision message for review {0}. Open application status.", decision.attempt());
	}

}
