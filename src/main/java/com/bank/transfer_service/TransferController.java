package com.bank.transfer_service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.bank.transfer_service.dto.*;

import java.util.List;

@RestController
@RequestMapping("/transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    public ResponseEntity<?> transfer(
            @RequestBody TransferRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey
    ) {
        TransferResponse response = transferService.transferMoney(request, idempotencyKey);
        return ResponseEntity.ok(response);

    }

    @GetMapping("/all")
    public ResponseEntity<?> getAllTransfers() {
        return ResponseEntity.ok(transferService.getAllTransfers());
    }


}
