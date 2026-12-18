package com.custiva.hub.onboarding.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.custiva.hub.shared.domain.ConflictException;
import com.custiva.hub.shared.domain.InvalidFieldException;

public record Contract(int version, Text text, String agreementVersion, Discount discount, Receipt receipt) {

	public enum Option {
		PERMANENT, FIXED, COMBINED
	}

	public record Text(String version, String agreement, String refundVersion, String refundAnnex,
			String offersVersion, String offersAnnex) {
	}

	public record Discount(Option optionCode, BigDecimal percentage) {
		public Discount {
			if (optionCode == null) {
				throw invalid("optionCode");
			}
			if (optionCode == Option.COMBINED) {
				if (percentage != null) {
					throw invalid("percentage");
				}
			}
			else if (percentage == null || percentage.signum() <= 0 || percentage.compareTo(BigDecimal.valueOf(100)) > 0) {
				throw invalid("percentage");
			}
		}
	}

	public record Signature(String agreementVersion, String refundVersion, String offersVersion, String fullName,
			boolean agreed) {
	}

	public record Receipt(UUID reference, String signer, Instant signedAt, String method, String agreementVersion) {
	}

	public static Contract ready(Text text) {
		return new Contract(0, text, text.version() + "-0", null, null);
	}

	public String status() {
		return receipt == null ? "ready" : "signed";
	}

	public boolean active(boolean consentCurrent) {
		return receipt != null && consentCurrent;
	}

	public String nextAction(boolean consentCurrent) {
		if (!consentCurrent) {
			return "renew_consent";
		}
		return receipt == null ? "review_agreement" : "home";
	}

	public Contract select(Discount choice) {
		requireReady();
		if (choice.equals(discount)) {
			return this;
		}
		return new Contract(version + 1, text, text.version() + "-" + (version + 1), choice, null);
	}

	public Contract sign(Signature input, Instant now) {
		requireReady();
		validate(input);
		Receipt signed = new Receipt(UUID.randomUUID(), input.fullName().strip(), now, "digital", agreementVersion);
		return new Contract(version + 1, text, agreementVersion, discount, signed);
	}

	public void validate(Signature input) {
		if (!input.agreed()) {
			throw invalid("agreed");
		}
		if (input.fullName() == null || input.fullName().isBlank() || input.fullName().length() > 150
				|| input.fullName().codePoints().anyMatch(Character::isISOControl)) {
			throw invalid("fullName");
		}
		if (!agreementVersion.equals(input.agreementVersion()) || !text.refundVersion().equals(input.refundVersion())
				|| !text.offersVersion().equals(input.offersVersion())) {
			throw new ConflictException("AGREEMENT_CHANGED", "Review the current agreement and both annexes.");
		}
	}

	private void requireReady() {
		if (receipt != null) {
			throw new ConflictException("CONTRACT_LOCKED", "This agreement is already signed.");
		}
	}

	private static InvalidFieldException invalid(String field) {
		return new InvalidFieldException(field, "INVALID", "Check the contract details.");
	}

}
