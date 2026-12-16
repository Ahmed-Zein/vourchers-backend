package com.custiva.hub.onboarding.domain;

import java.util.List;

import com.custiva.hub.shared.domain.InvalidFieldException;

/**
 * @param socialMediaUrl may be null
 * @param authorisedBrands empty when the seller holds no authorised dealership
 */
public record PersonalDetails(String firstName, String lastName, String countryCode, String governorateId,
		String jobTitle, String socialMediaUrl, int branchCount, String taxCardNumber,
		String commercialRegisterNumber, List<AuthorisedBrand> authorisedBrands) {

	public PersonalDetails {
		if (branchCount < 1) {
			throw new InvalidFieldException("branchCount", "INVALID", "Enter at least 1 branch.");
		}
		authorisedBrands = List.copyOf(authorisedBrands);
	}

	public record AuthorisedBrand(String brandName, String certificateReference) {
	}

}
