package com.saurabh.ridebooking.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.UUID;

/**
 * One login of a user, on one phone or API client. It is deleted when the user
 * logs out, and its access tokens stop working with it.
 */
@Entity
@Getter
@Setter
public class LoginSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    // Only hashes are stored, so a copy of the database can't be used to log in.
    @Column(nullable = false)
    private String refreshTokenHash;

    // The token that was last exchanged. It is still accepted, because the app
    // may never have received the answer with the new one.
    private String previousRefreshTokenHash;

    @Column(nullable = false)
    private Instant expiresAt;

}
