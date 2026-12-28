package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.entities.Payment;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.Wallet;

import java.util.Collection;

public interface PaymentService {

    /** Rejects a wallet ride the user cannot currently pay for. */
    void ensureWalletCanPay(User user, double fare);

    /** Records the payment for a finished ride, moving wallet money if chosen. */
    Payment payForRide(Ride ride);

    double getOutstandingAmount(User user);

    /** Pays the user's unpaid rides, oldest first, using already locked wallets. */
    void settleOutstandingPayments(User user, Collection<Wallet> lockedWallets);
}
