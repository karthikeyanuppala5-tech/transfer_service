package com.bank.transfer_service.exception;

public class DuplicateRequestInProgressException extends RuntimeException {

    public DuplicateRequestInProgressException(String message) {
        super(message);
    }
}
