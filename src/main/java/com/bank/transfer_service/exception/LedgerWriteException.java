package com.bank.transfer_service.exception;

public class LedgerWriteException extends RuntimeException{
    public LedgerWriteException(String message){
        super(message);
    }
}
