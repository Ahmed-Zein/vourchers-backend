package com.custiva.hub.onboarding.infrastructure;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import org.springframework.data.jpa.repository.JpaRepository;

interface SellerOnboardingEntities extends JpaRepository<SellerOnboardingEntity, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<SellerOnboardingEntity> findBySellerId(UUID sellerId);

}
