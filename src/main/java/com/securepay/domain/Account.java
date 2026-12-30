package com.securepay.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // LAZY: don't load the user row unless we actually need it
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private AppUser owner;

    @Column(name = "account_no", nullable = false, unique = true)
    private String accountNo;

    @Column(nullable = false)
    private String currency;

    // Always BigDecimal for money. Never double/float.
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(nullable = false)
    private String status;

    @Version
    private int version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** Used at signup: a new, empty INR account for this user. */
    public Account(AppUser owner, String accountNo) {
        this.owner = owner;
        this.accountNo = accountNo;
        this.currency = "INR";
        this.balance = BigDecimal.ZERO;
        this.status = "ACTIVE";
    }

    protected Account() { }

    public boolean isActive() { return "ACTIVE".equals(status); }

    public void debit(BigDecimal amount) {
        if (balance.compareTo(amount) < 0) {
            throw new IllegalStateException("Insufficient balance");
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        balance = balance.add(amount);
    }

    public Long getId() { return id; }
    public AppUser getOwner() { return owner; }
    public String getAccountNo() { return accountNo; }
    public String getCurrency() { return currency; }
    public BigDecimal getBalance() { return balance; }
    public String getStatus() { return status; }
    public int getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}
