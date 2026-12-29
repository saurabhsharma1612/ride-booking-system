package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    /** Users whose name or email contains the text. A null role means any. */
    @Query("""
        SELECT u
        FROM User u
        WHERE (LOCATE(LOWER(:search), LOWER(u.name)) > 0
            OR LOCATE(LOWER(:search), LOWER(u.email)) > 0)
          AND (:role IS NULL OR :role MEMBER OF u.roles)
        """)
    Page<User> search(String search, Role role, Pageable pageable);
}
