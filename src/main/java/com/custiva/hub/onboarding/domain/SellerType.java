package com.custiva.hub.onboarding.domain;

import java.util.Set;

import static com.custiva.hub.onboarding.domain.Offering.BOTH;
import static com.custiva.hub.onboarding.domain.Offering.EDUCATIONAL_SERVICES;
import static com.custiva.hub.onboarding.domain.Offering.MARKET;

/**
 * Declared in display order (A06). The design says the offering limits the types but gives no mapping, so the
 * offerings below are an assumption (docs/api/README.md, question 6).
 */
public enum SellerType {

	INDIVIDUAL_SELLER(ShopDetails.Kind.MARKET, Set.of(MARKET, BOTH)),
	EDUCATOR(ShopDetails.Kind.EDUCATION, Set.of(EDUCATIONAL_SERVICES, BOTH)),
	BUSINESS_OWNER(ShopDetails.Kind.MARKET, Set.of(MARKET, BOTH)),
	/** Sells products and also offers services such as equipment rental. */
	MAKER(ShopDetails.Kind.WORKSHOP, Set.of(MARKET, EDUCATIONAL_SERVICES, BOTH)),
	INSTITUTION(ShopDetails.Kind.EDUCATION, Set.of(EDUCATIONAL_SERVICES, BOTH));

	private final ShopDetails.Kind shopDetailsKind;

	private final Set<Offering> offerings;

	SellerType(ShopDetails.Kind shopDetailsKind, Set<Offering> offerings) {
		this.shopDetailsKind = shopDetailsKind;
		this.offerings = offerings;
	}

	public ShopDetails.Kind shopDetailsKind() {
		return shopDetailsKind;
	}

	public boolean isAvailableFor(Offering offering) {
		return offerings.contains(offering);
	}

}
