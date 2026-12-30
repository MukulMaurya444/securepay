package com.securepay.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "app_users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String mobile;

    @Column(nullable = false)
    private String status = "ACTIVE";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "password_hash")
    private String passwordHash;   // BCrypt hash; null = cannot log in (e.g. treasury)

    /** Used at signup. */
    public AppUser(String fullName, String email, String mobile, String passwordHash) {
        this.fullName = fullName;
        this.email = email;
        this.mobile = mobile;
        this.passwordHash = passwordHash;
    }

    public String getPasswordHash() { return passwordHash; }

    public boolean isActive() { return "ACTIVE".equals(status); }

    protected AppUser() { }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getMobile() { return mobile; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
