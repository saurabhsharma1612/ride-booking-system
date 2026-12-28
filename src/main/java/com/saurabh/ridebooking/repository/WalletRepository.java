package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.Wallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByUser(User user);

    // Always locks in id order, so transactions sharing wallets cannot deadlock.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.user IN :users ORDER BY w.id")
    List<Wallet> findByUsersForUpdate(Collection<User> users);
}
