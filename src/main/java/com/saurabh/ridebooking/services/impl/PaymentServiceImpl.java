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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;

    public PaymentServiceImpl(
            PaymentRepository paymentRepository,
            WalletRepository walletRepository,
            WalletTransactionRepository walletTransactionRepository
    ) {
        this.paymentRepository = paymentRepository;
        this.walletRepository = walletRepository;
        this.walletTransactionRepository = walletTransactionRepository;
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
            walletRepository.findByUserForUpdate(ride.getRider().getUser())
                    .ifPresent(wallet -> chargeIfCovered(wallet, payment));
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
    public void settleOutstandingPayments(Wallet lockedWallet) {

        for (Payment payment :
                paymentRepository.findByRide_Rider_UserAndPaymentStatusOrderById(
                        lockedWallet.getUser(),
                        PaymentStatus.PENDING
                )) {
            if (!chargeIfCovered(lockedWallet, payment)) {
                return;
            }
            paymentRepository.save(payment);
        }
    }

    private boolean chargeIfCovered(Wallet wallet, Payment payment) {

        if (wallet.getBalance() < payment.getAmount()) {
            return false;
        }

        wallet.setBalance(MoneyUtils.round(
                wallet.getBalance() - payment.getAmount()
        ));
        walletRepository.save(wallet);

        WalletTransaction transaction = new WalletTransaction();
        transaction.setWallet(wallet);
        transaction.setRide(payment.getRide());
        transaction.setAmount(payment.getAmount());
        transaction.setTransactionType(TransactionType.DEBIT);
        transaction.setTransactionMethod(TransactionMethod.RIDE);
        transaction.setTransactionId(UUID.randomUUID().toString());
        walletTransactionRepository.save(transaction);

        payment.setPaymentStatus(PaymentStatus.CONFIRMED);
        return true;
    }
}
