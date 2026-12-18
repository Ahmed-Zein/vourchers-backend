package com.custiva.hub.onboarding.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.custiva.hub.legal.LegalDocument;
import com.custiva.hub.legal.TermsConsent;
import com.custiva.hub.onboarding.domain.Contract;
import com.custiva.hub.onboarding.domain.Contracts;
import com.custiva.hub.onboarding.domain.Review;
import com.custiva.hub.onboarding.domain.SellerOnboarding;
import com.custiva.hub.onboarding.domain.SellerOnboardingRepository;
import com.custiva.hub.shared.domain.ConflictException;
import com.custiva.hub.shared.domain.InvalidFieldException;
import com.custiva.hub.shared.domain.SellerId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ContractService {

	private final SellerOnboardingRepository sellers;
	private final Contracts contracts;
	private final TermsConsent consent;
	private final Clock clock;
	private final String supportNumber;

	ContractService(SellerOnboardingRepository sellers, Contracts contracts, TermsConsent consent, Clock clock,
			@Value("${custiva.support.whatsapp:}") String supportNumber) {
		this.sellers = sellers;
		this.contracts = contracts;
		this.consent = consent;
		this.clock = clock;
		this.supportNumber = supportNumber;
	}

	public record Support(String whatsapp, String reference) {
	}

	public record View(Contract contract, boolean consentCurrent, Support support) {
	}

	public record Metrics(Integer redeemedToday, Integer soldThisWeek, Integer dueEgp) {
	}

	public record Home(String applicationStatus, String contractStatus, boolean active, String nextAction,
			List<String> allowedActions, List<String> deals, Metrics metrics, Support support) {
	}

	public void consent(SellerId seller, LegalDocument.Type type, String version, String action) {
		if (type == LegalDocument.Type.SELLER_TERMS && "accept".equals(action)) {
			consent.requireCurrent(version);
			consent.record(seller, version);
		}
		else if (type == LegalDocument.Type.PRIVACY_POLICY && "acknowledge".equals(action)) {
			consent.requirePrivacy(version);
			consent.acknowledgePrivacy(seller, version);
		}
		else {
			throw new InvalidFieldException("action", "INVALID", "Choose the action for this document.");
		}
	}

	private SellerOnboarding approved(SellerId seller) {
		return sellers.lock(seller).filter(s -> s.application().outcome() == Review.Outcome.APPROVED)
			.orElseThrow(() -> new ConflictException("NOT_APPROVED", "An approved application is required."));
	}

	private Support support(SellerOnboarding seller) {
		return supportNumber.isBlank() ? null : new Support(supportNumber, seller.application().id().toString());
	}

	private View view(SellerOnboarding seller, Contract contract) {
		return new View(contract, consent.currentFor(seller.sellerId()), support(seller));
	}

	public View current(SellerId seller) {
		return view(approved(seller), contracts.current(seller));
	}

	String nextAction(SellerId seller) {
		return contracts.current(seller).nextAction(consent.currentFor(seller));
	}

	private Contract version(SellerId seller, int expected) {
		var current = contracts.current(seller);
		if (current.version() != expected) {
			throw new ApplicationService.StaleVersion();
		}
		return current;
	}

	public View discount(SellerId seller, int expected, Contract.Discount choice) {
		var draft = approved(seller);
		var current = version(seller, expected);
		var updated = current.select(choice);
		if (current != updated) {
			contracts.append(seller, updated, "discount", null);
		}
		return view(draft, updated);
	}

	public View sign(SellerId seller, int expected, String key, Contract.Signature input) {
		var draft = approved(seller);
		var prior = contracts.replay(seller, "digital", key);
		if (prior.isPresent()) {
			var signed = prior.get();
			signed.validate(input);
			if (signed.version() != expected + 1 || !signed.receipt().signer().equals(input.fullName().strip())) {
				throw new ConflictException("KEY_REUSED", "This key was used for another signature.");
			}
			return view(draft, signed);
		}
		consent.checkConsent(seller, null, null);
		var signed = version(seller, expected).sign(input, clock.instant());
		contracts.append(seller, signed, "digital", key);
		return view(draft, signed);
	}

	@Transactional(readOnly = true)
	public Home home(SellerId seller) {
		var draft = sellers.find(seller).orElse(null);
		var actions = new ArrayList<>(List.of("home", "status"));
		var contact = draft == null ? null : support(draft);
		if (contact != null) {
			actions.add("support");
		}
		String status = "draft";
		String contractStatus = null;
		boolean active = false;
		String next = "offering";
		if (draft != null) {
			var app = draft.application();
			next = OnboardingViews.of(draft).nextAction();
			if (app.submitted()) {
				status = app.outcome() == Review.Outcome.PENDING ? "under_review"
						: app.outcome().name().toLowerCase(Locale.ROOT);
			}
			if (app.outcome() == Review.Outcome.APPROVED) {
				var contract = contracts.current(seller);
				boolean current = consent.currentFor(seller);
				contractStatus = contract.status();
				active = contract.active(current);
				next = contract.nextAction(current);
				actions.add("view_contract");
			}
		}
		if (!actions.contains(next)) {
			actions.add(next);
		}
		return new Home(status, contractStatus, active, next, actions, List.of(), new Metrics(null, null, null), contact);
	}

}
