package com.bank.transfer_service;

import com.bank.transfer_service.dto.TransferRequest;
import com.bank.transfer_service.dto.TransferResponse;
import com.bank.transfer_service.exception.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import com.bank.transfer_service.IdempotencyService;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class TransferService {

    private final TransferRepository transferRepository;
    private final LockService lockService;                 // NEW
    private final IdempotencyService idempotencyService;   // NEW
    private final RestTemplate restTemplate = new RestTemplate();

    // UPDATED constructor: inject LockService + IdempotencyService
    public TransferService(TransferRepository transferRepository,
                           LockService lockService,
                           IdempotencyService idempotencyService) {
        this.transferRepository = transferRepository;
        this.lockService = lockService;
        this.idempotencyService = idempotencyService;
    }

    @Transactional
    public TransferResponse transferMoney(TransferRequest request, String idempotencyKey) {

        // 0. Check if Redis already has a stored result
        String existing = idempotencyService.getStoredResult(idempotencyKey);
        if (existing != null) {
            return deserialize(existing);
        }

        // 1. Reserve idempotency key in Redis
        boolean reserved = idempotencyService.reserveKey(idempotencyKey);
        if (!reserved) {
            String stored = idempotencyService.getStoredResult(idempotencyKey);
            if (stored != null) {
                return deserialize(stored);
            }
            throw new DuplicateRequestInProgressException("Transfer already in progress");
        }

        Long fromId = request.getFromAccountId();
        Long toId   = request.getToAccountId();

        Long first = Math.min(fromId, toId);
        Long second = Math.max(fromId, toId);

        String firstLockKey = "lock:account:" + first;
        String secondLockKey = "lock:account:" + second;


        String firstToken = null;
        String secondToken   = null;

        try {
            // 2. Acquire locks with retry
            firstToken = tryAcquireWithRetry(firstLockKey);
           secondToken   = tryAcquireWithRetry(secondLockKey);

            try { Thread.sleep(10000); } catch (Exception ignored) {}


            // 3. Run your existing business logic (moved to helper)
            TransferResponse response = doBusinessLogic(request, idempotencyKey);

            // 4. Store result in Redis for idempotency
            idempotencyService.storeResult(idempotencyKey, serialize(response));

            return response;

        } finally {
            // 5. Always release locks
            if (secondToken != null) lockService.releaseLock(secondLockKey, secondToken);
            if (firstToken != null) lockService.releaseLock(firstLockKey, firstToken);

        }
    }

    // Your old logic moved here, unchanged
    private TransferResponse doBusinessLogic(TransferRequest request, String idempotencyKey) {

        // Keep DB idempotency as backup safety
        if (transferRepository.existsByIdempotencyKey(idempotencyKey)) {
            throw new DuplicateTransferException("Duplicate transfer request");
        }

        Transfer transfer = new Transfer();
        transfer.setFromAccountId(request.getFromAccountId());
        transfer.setToAccountId(request.getToAccountId());
        transfer.setAmount(request.getAmount());
        transfer.setStatus(TransferStatus.PENDING);
        transfer.setIdempotencyKey(idempotencyKey);
        transferRepository.save(transfer);

        try {
            // Debit
            try {
                restTemplate.postForObject(
                        "http://localhost:8081/accounts/debit?accountId=" + request.getFromAccountId()
                                + "&amount=" + request.getAmount(),
                        null,
                        Void.class
                );
            } catch (HttpClientErrorException.NotFound ex) {
                throw new AccountNotFoundException("Source account not found");
            } catch (HttpClientErrorException.BadRequest ex) {
                throw new InsufficientFundsException("Insufficient balance");
            }

            // Credit
            try {
                restTemplate.postForObject(
                        "http://localhost:8081/accounts/credit?accountId=" + request.getToAccountId()
                                + "&amount=" + request.getAmount(),
                        null,
                        Void.class
                );
            } catch (HttpClientErrorException.NotFound ex) {
                throw new AccountNotFoundException("Destination account not found");
            }

            // Ledger
            try {
                restTemplate.postForObject(
                        "http://localhost:8082/transactions/transfer?fromAccountId=" + request.getFromAccountId()
                                + "&toAccountId=" + request.getToAccountId()
                                + "&amount=" + request.getAmount(),
                        null,
                        Void.class
                );
            } catch (Exception ex) {
                throw new LedgerWriteException("Failed to write ledger entry");
            }

            // Success
            transfer.setStatus(TransferStatus.SUCCESS);
            transfer.setCompletedAt(LocalDateTime.now());
            transferRepository.save(transfer);

            return new TransferResponse(transfer.getId(), "SUCCESS", "Transfer completed");

        } catch (Exception e) {
            // Failure
            transfer.setStatus(TransferStatus.FAILED);
            transfer.setCompletedAt(LocalDateTime.now());
            transfer.setFailureReason(e.getMessage());
            transferRepository.save(transfer);
            throw e;
        }
    }

    public List<Transfer> getAllTransfers() {
        return transferRepository.findAll();
    }

    // Retry helper
    private String tryAcquireWithRetry(String key) {
        int maxAttempts = 3;
        long backoffMillis = 100;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            String token = lockService.acquireLock(key, Duration.ofSeconds(357));
            if (token != null) return token;

            if (attempt < maxAttempts) {
                try { Thread.sleep(backoffMillis); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }

        throw new LockAcquisitionException("Could not acquire lock for key: " + key);
    }

    // Simple serialization (you can replace with ObjectMapper)
    private String serialize(TransferResponse response) {
        return response.getTransferId() + "|" + response.getStatus() + "|" + response.getMessage();
    }

    private TransferResponse deserialize(String json) {
        String[] parts = json.split("\\|");
        Long id = Long.parseLong(parts[0]);
        return new TransferResponse(id, parts[1], parts[2]);
    }
}
