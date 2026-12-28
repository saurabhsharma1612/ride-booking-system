package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.WalletDto;
import com.saurabh.ridebooking.dto.WalletTransactionDto;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.Wallet;
import com.saurabh.ridebooking.entities.WalletTransaction;
import com.saurabh.ridebooking.entities.enums.TransactionMethod;
import com.saurabh.ridebooking.entities.enums.TransactionType;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.PaymentRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.repository.WalletRepository;
import com.saurabh.ridebooking.repository.WalletTransactionRepository;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.WalletService;
import com.saurabh.ridebooking.utils.MoneyUtils;
import com.saurabh.ridebooking.utils.PaginationUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class WalletServiceImpl implements WalletService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;
    private final boolean simulatedTopUpEnabled;

    public WalletServiceImpl(
            UserRepository userRepository,
            WalletRepository walletRepository,
            WalletTransactionRepository walletTransactionRepository,
            PaymentRepository paymentRepository,
            PaymentService paymentService,
            @Value("${wallet.simulated-top-up-enabled:false}")
            boolean simulatedTopUpEnabled
    ) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.paymentRepository = paymentRepository;
        this.paymentService = paymentService;
        this.simulatedTopUpEnabled = simulatedTopUpEnabled;
    }

    @Override
    @Transactional(readOnly = true)
    public WalletDto getMyWallet() {

        User user = getCurrentUser();
        Wallet wallet = walletRepository.findByUser(user)
                .orElseThrow(this::walletNotFound);

        return toWalletDto(wallet);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDto<WalletTransactionDto> getMyTransactions(
            int page,
            int size
    ) {

        Wallet wallet = walletRepository.findByUser(getCurrentUser())
                .orElseThrow(this::walletNotFound);

        return PageResponseDto.from(
                walletTransactionRepository.findByWalletOrderByIdDesc(
                        wallet,
                        PaginationUtils.createPageRequest(page, size)
                ).map(this::toTransactionDto)
        );
    }

    @Override
    @Transactional
    public WalletDto topUp(BigDecimal amount) {

        // No payment provider is connected, so nobody is actually charged.
        // Keep this off outside development or riders get free credit.
        if (!simulatedTopUpEnabled) {
            throw new IllegalStateException("Wallet top-up is not available");
        }

        User user = getCurrentUser();

        // Unpaid rides are settled below, so lock their drivers' wallets too.
        List<User> users = new ArrayList<>(
                paymentRepository.findDriversAwaitingPaymentFrom(user)
        );
        users.add(user);
        List<Wallet> lockedWallets = walletRepository.findByUsersForUpdate(users);

        Wallet wallet = lockedWallets.stream()
                .filter(locked -> locked.getUser().getId() == user.getId())
                .findFirst()
                .orElseThrow(this::walletNotFound);

        wallet.setBalance(MoneyUtils.round(
                wallet.getBalance() + amount.doubleValue()
        ));
        walletRepository.save(wallet);

        WalletTransaction transaction = new WalletTransaction();
        transaction.setWallet(wallet);
        transaction.setAmount(MoneyUtils.round(amount.doubleValue()));
        transaction.setTransactionType(TransactionType.CREDIT);
        transaction.setTransactionMethod(TransactionMethod.BANKING);
        transaction.setTransactionId("SIMULATED-" + UUID.randomUUID());
        walletTransactionRepository.save(transaction);

        paymentService.settleOutstandingPayments(user, lockedWallets);

        return toWalletDto(wallet);
    }

    private User getCurrentUser() {

        String email = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private ResourceNotFoundException walletNotFound() {
        return new ResourceNotFoundException("Wallet not found");
    }

    private WalletDto toWalletDto(Wallet wallet) {
        return new WalletDto(
                wallet.getBalance(),
                paymentService.getOutstandingAmount(wallet.getUser())
        );
    }

    private WalletTransactionDto toTransactionDto(WalletTransaction transaction) {
        return new WalletTransactionDto(
                transaction.getId(),
                transaction.getAmount(),
                transaction.getTransactionType(),
                transaction.getTransactionMethod(),
                transaction.getRide() == null ? null : transaction.getRide().getId(),
                transaction.getTransactionId(),
                transaction.getTimeStamp()
        );
    }
}
