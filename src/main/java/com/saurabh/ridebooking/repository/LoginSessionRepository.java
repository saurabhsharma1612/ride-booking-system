package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.LoginSession;
import com.saurabh.ridebooking.entities.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LoginSessionRepository extends JpaRepository<LoginSession, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM LoginSession s WHERE s.id = :id")
    Optional<LoginSession> findByIdForUpdate(UUID id);

    void deleteByUserAndExpiresAtBefore(User user, Instant time);
}
