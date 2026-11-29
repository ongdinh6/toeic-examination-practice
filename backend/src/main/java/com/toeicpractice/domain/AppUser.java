package com.toeicpractice.domain;

import java.time.Instant;

import jakarta.persistence.*;

/** A learner who registered with a username and password. */
@Entity
@Table(name = "app_user")
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public String username;
    @Column(name = "password_hash")
    public String passwordHash;
    public boolean locked;
    /** {@code LEARNER} or {@code ADMIN} (auth.Role); the admin can promote any registered account. */
    public String role = "LEARNER";
    /** Key from auth.Avatars; {@code null} means "derived from the username". */
    public String avatar;
    @Column(name = "created_at", updatable = false)
    public Instant createdAt = Instant.now();
    @Column(name = "last_login_at")
    public Instant lastLoginAt;
}
