package com.saurabh.ridebooking.controllers;

import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.WalletDto;
import com.saurabh.ridebooking.dto.WalletTopUpDto;
import com.saurabh.ridebooking.dto.WalletTransactionDto;
import com.saurabh.ridebooking.services.WalletService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/wallet")
@PreAuthorize("hasAnyRole('USER', 'DRIVER')")
@Validated
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping
    public ResponseEntity<WalletDto> getMyWallet() {

        return ResponseEntity.ok(walletService.getMyWallet());
    }

    @GetMapping("/transactions")
    public ResponseEntity<PageResponseDto<WalletTransactionDto>> getMyTransactions(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page must be zero or greater") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "Size must be at least 1")
            @Max(value = 100, message = "Size must not exceed 100") int size
    ) {

        return ResponseEntity.ok(walletService.getMyTransactions(page, size));
    }

    @PostMapping("/top-up")
    public ResponseEntity<WalletDto> topUp(
            @RequestBody @Valid WalletTopUpDto topUpDto
    ) {

        return ResponseEntity.ok(walletService.topUp(topUpDto.getAmount()));
    }
}
