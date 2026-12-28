package com.saurabh.ridebooking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WalletTopUpDto {

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1", message = "Amount must be at least 1")
    @DecimalMax(value = "10000", message = "Amount must not exceed 10000")
    @Digits(integer = 5, fraction = 2, message = "Amount must have at most 2 decimal places")
    private BigDecimal amount;
}
