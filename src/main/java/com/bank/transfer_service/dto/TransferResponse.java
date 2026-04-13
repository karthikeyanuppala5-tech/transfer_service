package com.bank.transfer_service.dto;


public class TransferResponse {
    private Long transferId;
    private String status;
    private String message;

    public TransferResponse(Long transferId, String status, String message) {
        this.transferId = transferId;
        this.status = status;
        this.message = message;
    }

    public Long getTransferId() {
        return transferId;
    }

    public void setTransferId(Long transferId) {
        this.transferId = transferId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
