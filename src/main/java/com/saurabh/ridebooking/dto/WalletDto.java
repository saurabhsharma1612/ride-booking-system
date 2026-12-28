package com.saurabh.ridebooking.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WalletDto {

    private Double balance;

    /** Total of finished wallet rides the balance could not cover yet. */
    private Double outstandingAmount;
}
