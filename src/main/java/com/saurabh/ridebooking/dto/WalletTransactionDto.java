package com.saurabh.ridebooking.dto;

import com.saurabh.ridebooking.entities.enums.TransactionMethod;
import com.saurabh.ridebooking.entities.enums.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WalletTransactionDto {

    private Long id;

    private Double amount;

    private TransactionType transactionType;

    private TransactionMethod transactionMethod;

    private Long rideId;

    private String transactionId;

    private LocalDateTime timeStamp;
}
