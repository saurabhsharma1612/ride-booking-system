package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.entities.Payment;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.Wallet;

public interface PaymentService {

    /** Rejects a wallet ride the user cannot currently pay for. */
    void ensureWalletCanPay(User user, double fare);

    /** Records the payment for a finished ride, charging the wallet if chosen. */
    Payment payForRide(Ride ride);

    double getOutstandingAmount(User user);

    /** Pays unpaid rides, oldest first. The wallet must already be locked. */
    void settleOutstandingPayments(Wallet lockedWallet);
}
