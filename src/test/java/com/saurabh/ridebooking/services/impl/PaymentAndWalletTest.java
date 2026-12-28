package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.WalletDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Payment;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.Wallet;
import com.saurabh.ridebooking.entities.WalletTransaction;
import com.saurabh.ridebooking.entities.enums.PaymentMethod;
import com.saurabh.ridebooking.entities.enums.PaymentStatus;
import com.saurabh.ridebooking.entities.enums.TransactionType;
import com.saurabh.ridebooking.repository.PaymentRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.repository.WalletRepository;
import com.saurabh.ridebooking.repository.WalletTransactionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PaymentAndWalletTest {

    private PaymentRepository paymentRepository;
    private WalletRepository walletRepository;
    private WalletTransactionRepository transactionRepository;
    private UserRepository userRepository;
    private PaymentServiceImpl paymentService;
    private User user;
    private Wallet wallet;
    private User driverUser;
    private Wallet driverWallet;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        walletRepository = mock(WalletRepository.class);
        transactionRepository = mock(WalletTransactionRepository.class);
        userRepository = mock(UserRepository.class);
        paymentService = new PaymentServiceImpl(
                paymentRepository, walletRepository, transactionRepository, 10
        );

        user = new User();
        user.setId(1L);
        user.setEmail("rider@example.com");
        wallet = new Wallet();
        wallet.setUser(user);
        wallet.setBalance(100.0);
        driverUser = new User();
        driverUser.setId(2L);
        driverWallet = new Wallet();
        driverWallet.setUser(driverUser);
        driverWallet.setBalance(5.0);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("rider@example.com", null)
        );
        when(userRepository.findByEmail("rider@example.com")).thenReturn(Optional.of(user));
        when(walletRepository.findByUser(user)).thenReturn(Optional.of(wallet));
        when(walletRepository.findByUsersForUpdate(any()))
                .thenReturn(List.of(wallet, driverWallet));
        when(paymentRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void walletRideMovesTheFareToTheDriverMinusCommission() {
        Ride ride = ride(PaymentMethod.WALLET, 60.456);

        Payment payment = paymentService.payForRide(ride);

        assertEquals(PaymentStatus.CONFIRMED, payment.getPaymentStatus());
        assertEquals(60.46, payment.getAmount());
        assertSame(ride, payment.getRide());
        assertEquals(39.54, wallet.getBalance());
        assertEquals(6.05, payment.getCommission());
        assertEquals(59.41, driverWallet.getBalance());
        ArgumentCaptor<WalletTransaction> saved =
                ArgumentCaptor.forClass(WalletTransaction.class);
        verify(transactionRepository, times(2)).save(saved.capture());
        WalletTransaction debit = saved.getAllValues().get(0);
        assertSame(wallet, debit.getWallet());
        assertEquals(TransactionType.DEBIT, debit.getTransactionType());
        assertEquals(60.46, debit.getAmount());
        assertSame(ride, debit.getRide());
        WalletTransaction credit = saved.getAllValues().get(1);
        assertSame(driverWallet, credit.getWallet());
        assertEquals(TransactionType.CREDIT, credit.getTransactionType());
        assertEquals(54.41, credit.getAmount());
        assertSame(ride, credit.getRide());
    }

    @Test
    void cashRideIsRecordedWithoutTouchingTheWallet() {
        Payment payment = paymentService.payForRide(ride(PaymentMethod.CASH, 60.0));

        assertEquals(PaymentMethod.CASH, payment.getPaymentMethod());
        assertEquals(PaymentStatus.CONFIRMED, payment.getPaymentStatus());
        assertEquals(100.0, wallet.getBalance());
        verifyNoInteractions(walletRepository, transactionRepository);
    }

    @Test
    void uncoveredWalletRideStaysPendingAndIsNotPartlyCharged() {
        Payment payment = paymentService.payForRide(ride(PaymentMethod.WALLET, 100.01));

        assertEquals(PaymentStatus.PENDING, payment.getPaymentStatus());
        assertEquals(5.0, driverWallet.getBalance());
        assertEquals(100.0, wallet.getBalance());
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void walletRequestsNeedEnoughBalanceAndNoUnpaidRide() {
        assertDoesNotThrow(() -> paymentService.ensureWalletCanPay(user, 100.0));
        assertThrows(
                IllegalStateException.class,
                () -> paymentService.ensureWalletCanPay(user, 100.01)
        );

        unpaid(pending(5.0));
        assertThrows(
                IllegalStateException.class,
                () -> paymentService.ensureWalletCanPay(user, 10.0)
        );
    }

    @Test
    void topUpCreditsTheWalletAndPaysUnpaidRidesOldestFirst() {
        Payment older = pending(120.0);
        Payment newer = pending(50.0);
        unpaid(older, newer);

        walletService(true).topUp(new BigDecimal("40.10"));

        assertEquals(PaymentStatus.CONFIRMED, older.getPaymentStatus());
        assertEquals(PaymentStatus.PENDING, newer.getPaymentStatus());
        assertEquals(20.1, wallet.getBalance());
        assertEquals(113.0, driverWallet.getBalance());
        verify(transactionRepository, times(3)).save(any());
    }

    @Test
    void commissionMustBeAPercentage() {
        for (double invalid : new double[]{-1, 100.5, Double.NaN}) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new PaymentServiceImpl(
                            paymentRepository, walletRepository,
                            transactionRepository, invalid
                    )
            );
        }
    }

    @Test
    void walletShowsBalanceAndOutstandingAmount() {
        unpaid(pending(120.0), pending(50.5));

        assertEquals(new WalletDto(100.0, 170.5), walletService(true).getMyWallet());
    }

    @Test
    void topUpIsRefusedUnlessSimulationIsEnabled() {
        assertThrows(
                IllegalStateException.class,
                () -> walletService(false).topUp(BigDecimal.TEN)
        );

        assertEquals(100.0, wallet.getBalance());
        verifyNoInteractions(transactionRepository);
    }

    private WalletServiceImpl walletService(boolean simulatedTopUpEnabled) {
        return new WalletServiceImpl(
                userRepository, walletRepository, transactionRepository,
                paymentRepository, paymentService, simulatedTopUpEnabled
        );
    }

    private void unpaid(Payment... payments) {
        when(paymentRepository.findByRide_Rider_UserAndPaymentStatusOrderById(
                user, PaymentStatus.PENDING
        )).thenReturn(List.of(payments));
    }

    private Payment pending(double amount) {
        Payment payment = new Payment();
        payment.setRide(ride(PaymentMethod.WALLET, amount));
        payment.setAmount(amount);
        payment.setPaymentStatus(PaymentStatus.PENDING);
        return payment;
    }

    private Ride ride(PaymentMethod method, double fare) {
        Rider rider = new Rider();
        rider.setUser(user);
        Driver driver = new Driver();
        driver.setUser(driverUser);
        Ride ride = new Ride();
        ride.setRider(rider);
        ride.setDriver(driver);
        ride.setPaymentMethod(method);
        ride.setFare(fare);
        return ride;
    }
}
