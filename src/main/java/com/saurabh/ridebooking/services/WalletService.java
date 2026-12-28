package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.WalletDto;
import com.saurabh.ridebooking.dto.WalletTransactionDto;

import java.math.BigDecimal;

public interface WalletService {

    WalletDto getMyWallet();

    PageResponseDto<WalletTransactionDto> getMyTransactions(int page, int size);

    WalletDto topUp(BigDecimal amount);
}
