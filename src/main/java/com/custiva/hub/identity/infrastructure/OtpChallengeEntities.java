package com.custiva.hub.identity.infrastructure;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface OtpChallengeEntities extends JpaRepository<OtpChallengeEntity, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<OtpChallengeEntity> findWithLockById(UUID id);

}
