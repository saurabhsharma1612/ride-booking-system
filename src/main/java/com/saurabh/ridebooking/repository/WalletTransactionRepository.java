package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.Wallet;
import com.saurabh.ridebooking.entities.WalletTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WalletTransactionRepository
        extends JpaRepository<WalletTransaction, Long> {

    Page<WalletTransaction> findByWalletOrderByIdDesc(
            Wallet wallet,
            Pageable pageable
    );
}
