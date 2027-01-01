package com.securepay.service;

import com.securepay.domain.Account;
import com.securepay.domain.AuditLog;
import com.securepay.domain.FundTransfer;
import com.securepay.domain.LedgerEntry;
import com.securepay.domain.LedgerEntry.Direction;
import com.securepay.error.ApiException;
import com.securepay.repository.AccountRepository;
import com.securepay.repository.AuditLogRepository;
import com.securepay.repository.FundTransferRepository;
import com.securepay.repository.LedgerEntryRepository;
import com.securepay.web.dto.Dtos.TransferRequest;
import com.securepay.web.dto.Dtos.TransferResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;

@Service
public class TransferService {

    private final AccountRepository accounts;
    private final FundTransferRepository transfers;
    private final LedgerEntryRepository ledger;
    private final AuditLogRepository audit;

    public TransferService(AccountRepository accounts, FundTransferRepository transfers,
                           LedgerEntryRepository ledger, AuditLogRepository audit) {
        this.accounts = accounts;
        this.transfers = transfers;
        this.ledger = ledger;
        this.audit = audit;
    }

    /**
     * Moves money between two accounts atomically.
     * Everything inside this method commits together or rolls back together.
     */
    @Transactional
    public TransferResponse transfer(TransferRequest req, String idempotencyKey, Long userId) {

        // 1. Idempotency: a retried request (network timeout on the phone) must not pay twice.
        Optional<FundTransfer> existing = transfers.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            FundTransfer t = existing.get();
            boolean samePayload = t.getFromAccount().getAccountNo().equals(req.fromAccountNo())
                    && t.getToAccount().getAccountNo().equals(req.toAccountNo())
                    && t.getAmount().compareTo(req.amount()) == 0
                    && t.getFromAccount().getOwner().getId().equals(userId);   // NEW: must be the same user
            if (!samePayload) {
                throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                        "Idempotency-Key was already used for a different request");
            }
            return toResponse(t, true);
        }

        if (req.fromAccountNo().equals(req.toAccountNo())) {
            throw ApiException.unprocessable("SAME_ACCOUNT", "Cannot transfer to the same account");
        }
        // Ownership: you may only send money FROM your own account (sending TO anyone is fine)
        accounts.findByAccountNoAndOwnerId(req.fromAccountNo(), userId)
                .orElseThrow(() -> ApiException.notFound("Account " + req.fromAccountNo()));
        // 2. Lock both rows in a fixed order (sorted by account number).
        //    If T1 locks A then B while T2 locks B then A, they deadlock. Fixed order prevents that.
        boolean fromFirst = req.fromAccountNo().compareTo(req.toAccountNo()) < 0;
        Account first  = lock(fromFirst ? req.fromAccountNo() : req.toAccountNo());
        Account second = lock(fromFirst ? req.toAccountNo()   : req.fromAccountNo());
        Account from = fromFirst ? first : second;
        Account to   = fromFirst ? second : first;

        // 3. Business rules
        if (!from.isActive() || !to.isActive()) {
            throw ApiException.unprocessable("ACCOUNT_INACTIVE", "One of the accounts is not active");
        }
        if (!from.getCurrency().equals(to.getCurrency())) {
            throw ApiException.unprocessable("CURRENCY_MISMATCH", "Accounts use different currencies");
        }
        if (from.getBalance().compareTo(req.amount()) < 0) {
            throw ApiException.unprocessable("INSUFFICIENT_FUNDS", "Insufficient balance");
        }

        // 4. Move the money, then record it: transfer row + two ledger rows + audit row
        from.debit(req.amount());
        to.credit(req.amount());

        FundTransfer transfer = transfers.save(new FundTransfer(
                newTxnRef(), from, to, req.amount(), idempotencyKey, req.remarks()));

        ledger.save(new LedgerEntry(transfer, from, Direction.DEBIT,  req.amount()));
        ledger.save(new LedgerEntry(transfer, to,   Direction.CREDIT, req.amount()));

        audit.save(new AuditLog("api", "TRANSFER", "FUND_TRANSFER", transfer.getTxnRef(),
                "from=" + from.getAccountNo() + " to=" + to.getAccountNo() + " amount=" + req.amount()));

        // Account balance changes are flushed automatically on commit (JPA dirty checking).
        return toResponse(transfer, false);
    }

    private Account lock(String accountNo) {
        return accounts.findByAccountNoForUpdate(accountNo)
                .orElseThrow(() -> ApiException.notFound("Account " + accountNo));
    }

    private static String newTxnRef() {
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return "SP" + date + rand;
    }

    private static TransferResponse toResponse(FundTransfer t, boolean replayed) {
        return new TransferResponse(
                t.getTxnRef(),
                t.getFromAccount().getAccountNo(),
                t.getToAccount().getAccountNo(),
                t.getAmount(),
                t.getCurrency(),
                t.getStatus().name(),
                t.getCreatedAt(),
                replayed);
    }
}
