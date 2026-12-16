package com.securepay.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

/** Insert-only. One DEBIT + one CREDIT row per transfer (double-entry bookkeeping). */
@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {

    public enum Direction { DEBIT, CREDIT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transfer_id")
    private FundTransfer transfer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Direction direction;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected LedgerEntry() { }

    public LedgerEntry(FundTransfer transfer, Account account, Direction direction, BigDecimal amount) {
        this.transfer = transfer;
        this.account = account;
        this.direction = direction;
        this.amount = amount;
        this.balanceAfter = account.getBalance();   // call after debit/credit is applied
    }

    public Long getId() { return id; }
    public FundTransfer getTransfer() { return transfer; }
    public Account getAccount() { return account; }
    public Direction getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public Instant getCreatedAt() { return createdAt; }
}
