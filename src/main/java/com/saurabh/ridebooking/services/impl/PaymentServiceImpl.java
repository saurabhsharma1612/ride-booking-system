package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.entities.Payment;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.Wallet;
import com.saurabh.ridebooking.entities.WalletTransaction;
import com.saurabh.ridebooking.entities.enums.PaymentMethod;
import com.saurabh.ridebooking.entities.enums.PaymentStatus;
import com.saurabh.ridebooking.entities.enums.TransactionMethod;
import com.saurabh.ridebooking.entities.enums.TransactionType;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.PaymentRepository;
import com.saurabh.ridebooking.repository.WalletRepository;
import com.saurabh.ridebooking.repository.WalletTransactionRepository;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.utils.MoneyUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final double commissionPercent;

    public PaymentServiceImpl(
            PaymentRepository paymentRepository,
            WalletRepository walletRepository,
            WalletTransactionRepository walletTransactionRepository,
            @Value("${ride.commission-percent}") double commissionPercent
    ) {
        if (!(commissionPercent >= 0 && commissionPercent <= 100)) {
            throw new IllegalArgumentException(
                    "ride.commission-percent must be between 0 and 100"
            );
        }

        this.paymentRepository = paymentRepository;
        this.walletRepository = walletRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.commissionPercent = commissionPercent;
    }

    @Override
    @Transactional(readOnly = true)
    public void ensureWalletCanPay(User user, double fare) {

        Wallet wallet = walletRepository.findByUser(user)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found"));

        if (getOutstandingAmount(user) > 0) {
            throw new IllegalStateException(
                    "Top up your wallet to pay for your previous ride first"
            );
        }

        if (wallet.getBalance() < MoneyUtils.round(fare)) {
            throw new IllegalStateException(
                    "Insufficient wallet balance for this ride"
            );
        }
    }

    @Override
    @Transactional
    public Payment payForRide(Ride ride) {

        Payment payment = new Payment();
        payment.setRide(ride);
        payment.setAmount(MoneyUtils.round(ride.getFare()));
        payment.setPaymentStatus(PaymentStatus.PENDING);

        if (ride.getPaymentMethod() == PaymentMethod.WALLET) {
            payment.setPaymentMethod(PaymentMethod.WALLET);
            // The balance may have dropped since the ride was requested. The
            // driver must still be able to end the ride, so an uncovered
            // payment stays PENDING until the rider tops up.
            transferIfCovered(
                    payment,
                    walletRepository.findByUsersForUpdate(List.of(
                            ride.getRider().getUser(),
                            ride.getDriver().getUser()
                    ))
            );
        } else {
            // Cash is handed to the driver when the ride ends.
            payment.setPaymentMethod(PaymentMethod.CASH);
            payment.setPaymentStatus(PaymentStatus.CONFIRMED);
        }

        return paymentRepository.save(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public double getOutstandingAmount(User user) {

        return MoneyUtils.round(
                paymentRepository.findByRide_Rider_UserAndPaymentStatusOrderById(
                                user,
                                PaymentStatus.PENDING
                        ).stream()
                        .mapToDouble(Payment::getAmount)
                        .sum()
        );
    }

    @Override
    @Transactional
    public void settleOutstandingPayments(
            User user,
            Collection<Wallet> lockedWallets
    ) {

        for (Payment payment :
                paymentRepository.findByRide_Rider_UserAndPaymentStatusOrderById(
                        user,
                        PaymentStatus.PENDING
                )) {
            if (!transferIfCovered(payment, lockedWallets)) {
                return;
            }
            paymentRepository.save(payment);
        }
    }

    private boolean transferIfCovered(
            Payment payment,
            Collection<Wallet> lockedWallets
    ) {

        Ride ride = payment.getRide();
        Wallet riderWallet = findWallet(lockedWallets, ride.getRider().getUser());
        Wallet driverWallet = findWallet(lockedWallets, ride.getDriver().getUser());

        if (riderWallet == null
                || driverWallet == null
                || riderWallet.getBalance() < payment.getAmount()) {
            return false;
        }

        double commission = MoneyUtils.round(
                payment.getAmount() * commissionPercent / 100
        );

        move(riderWallet, ride, TransactionType.DEBIT, payment.getAmount());
        move(
                driverWallet,
                ride,
                TransactionType.CREDIT,
                MoneyUtils.round(payment.getAmount() - commission)
        );

        payment.setCommission(commission);
        payment.setPaymentStatus(PaymentStatus.CONFIRMED);
        return true;
    }

    private Wallet findWallet(Collection<Wallet> wallets, User user) {

        return wallets.stream()
                .filter(wallet -> wallet.getUser().getId() == user.getId())
                .findFirst()
                .orElse(null);
    }

    private void move(
            Wallet wallet,
            Ride ride,
            TransactionType type,
            double amount
    ) {

        wallet.setBalance(MoneyUtils.round(
                type == TransactionType.CREDIT
                        ? wallet.getBalance() + amount
                        : wallet.getBalance() - amount
        ));
        walletRepository.save(wallet);

        WalletTransaction transaction = new WalletTransaction();
        transaction.setWallet(wallet);
        transaction.setRide(ride);
        transaction.setAmount(amount);
        transaction.setTransactionType(type);
        transaction.setTransactionMethod(TransactionMethod.RIDE);
        transaction.setTransactionId(UUID.randomUUID().toString());
        walletTransactionRepository.save(transaction);
    }
}
