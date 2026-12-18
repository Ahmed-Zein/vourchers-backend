package com.custiva.hub.onboarding.web;

import java.util.List;

import com.custiva.hub.legal.LegalDocument;
import com.custiva.hub.onboarding.application.ContractService;
import com.custiva.hub.onboarding.domain.Contract;
import com.custiva.hub.shared.domain.SellerId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/seller")
class ContractController {

	private final ContractService contracts;

	ContractController(ContractService contracts) {
		this.contracts = contracts;
	}

	record Consent(@NotBlank String version, @NotBlank String action) {
	}

	record State(int version, String status, String agreementVersion, String agreement, String refundVersion,
			String refundAnnex, String offersVersion, String offersAnnex, List<Contract.Option> discountOptions,
			Contract.Discount discount, boolean consentCurrent, boolean active, String nextAction,
			Contract.Receipt receipt, ContractService.Support support) {
	}

	@PutMapping("/consents/{type}")
	Consent consent(@AuthenticationPrincipal Jwt jwt, @PathVariable LegalDocument.Type type,
			@Valid @RequestBody Consent input) {
		contracts.consent(owner(jwt), type, input.version(), input.action());
		return input;
	}

	@GetMapping("/home")
	ContractService.Home home(@AuthenticationPrincipal Jwt jwt) {
		return contracts.home(owner(jwt));
	}

	@GetMapping("/contract")
	ResponseEntity<State> current(@AuthenticationPrincipal Jwt jwt) {
		return response(contracts.current(owner(jwt)), HttpStatus.OK);
	}

	@PutMapping("/contract/discount-selection")
	ResponseEntity<State> select(@AuthenticationPrincipal Jwt jwt, @RequestBody Contract.Discount choice,
			@RequestHeader(name = "If-Match", required = false) String tag) {
		return response(contracts.discount(owner(jwt), RequestConditions.version(tag), choice), HttpStatus.OK);
	}

	@PostMapping("/contract/signatures")
	ResponseEntity<State> sign(@AuthenticationPrincipal Jwt jwt, @RequestBody Contract.Signature signature,
			@RequestHeader(name = "If-Match", required = false) String tag,
			@RequestHeader(name = "Idempotency-Key", required = false) String key) {
		return response(contracts.sign(owner(jwt), RequestConditions.version(tag), RequestConditions.requestKey(key),
				signature), HttpStatus.CREATED);
	}

	@GetMapping("/contract/document")
	ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt) throws java.io.IOException {
		var contract = contracts.current(owner(jwt)).contract();
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
			.header("Content-Disposition", "attachment; filename=agreement.pdf").body(AgreementPdf.render(contract));
	}

	private static SellerId owner(Jwt jwt) {
		return SellerId.of(jwt.getSubject());
	}

	private static ResponseEntity<State> response(ContractService.View view, HttpStatus status) {
		Contract c = view.contract();
		var text = c.text();
		var state = new State(c.version(), c.status(), c.agreementVersion(), text.agreement(), text.refundVersion(),
				text.refundAnnex(), text.offersVersion(), text.offersAnnex(), List.of(Contract.Option.values()),
				c.discount(), view.consentCurrent(), c.active(view.consentCurrent()), c.nextAction(view.consentCurrent()),
				c.receipt(), view.support());
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
			.eTag("\"" + c.version() + "\"").body(state);
	}

}
