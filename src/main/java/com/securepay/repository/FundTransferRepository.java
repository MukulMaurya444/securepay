package com.securepay.repository;

import com.securepay.domain.FundTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FundTransferRepository extends JpaRepository<FundTransfer, Long> {

    Optional<FundTransfer> findByIdempotencyKey(String idempotencyKey);
}
