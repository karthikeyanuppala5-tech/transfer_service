package com.bank.transfer_service;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
    boolean existsByIdempotencyKey(String idempotencyKey);
}
