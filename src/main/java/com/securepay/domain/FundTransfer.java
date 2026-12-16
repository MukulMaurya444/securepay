package com.securepay.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "fund_transfers")
public class FundTransfer {

    public enum Status { SUCCESS, FAILED, REVERSED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "txn_ref", nullable = false, unique = true)
    private String txnRef;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_account_id")
    private Account fromAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_account_id")
    private Account toAccount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(name = "idempotency_key", nullable = false, unique = true)
    private String idempotencyKey;

    private String remarks;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected FundTransfer() { }

    public FundTransfer(String txnRef, Account from, Account to, BigDecimal amount,
                        String idempotencyKey, String remarks) {
        this.txnRef = txnRef;
        this.fromAccount = from;
        this.toAccount = to;
        this.amount = amount;
        this.currency = from.getCurrency();
        this.status = Status.SUCCESS;
        this.idempotencyKey = idempotencyKey;
        this.remarks = remarks;
    }

    public Long getId() { return id; }
    public String getTxnRef() { return txnRef; }
    public Account getFromAccount() { return fromAccount; }
    public Account getToAccount() { return toAccount; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public Status getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRemarks() { return remarks; }
    public Instant getCreatedAt() { return createdAt; }
}
