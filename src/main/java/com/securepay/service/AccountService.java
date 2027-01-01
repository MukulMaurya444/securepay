package com.securepay.service;

import com.securepay.domain.Account;
import com.securepay.domain.LedgerEntry;
import com.securepay.error.ApiException;
import com.securepay.repository.AccountRepository;
import com.securepay.repository.LedgerEntryRepository;
import com.securepay.web.dto.Dtos.AccountResponse;
import com.securepay.web.dto.Dtos.PageResponse;
import com.securepay.web.dto.Dtos.StatementEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class AccountService {

    private final AccountRepository accounts;
    private final LedgerEntryRepository ledger;

    public AccountService(AccountRepository accounts, LedgerEntryRepository ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    public List<AccountResponse> myAccounts(Long userId) {
        return accounts.findByOwnerIdOrderByIdAsc(userId).stream().map(this::toResponse).toList();
    }

    public AccountResponse getAccount(Long userId, String accountNo) {
        return toResponse(findOwned(userId, accountNo));
    }

    public PageResponse<StatementEntry> statement(Long userId, String accountNo, int page, int size) {
        Account a = findOwned(userId, accountNo);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<LedgerEntry> rows = ledger.findByAccountIdOrderByIdDesc(a.getId(), PageRequest.of(Math.max(page, 0), safeSize));
        return new PageResponse<>(
                rows.map(e -> new StatementEntry(
                        e.getTransfer().getTxnRef(),
                        e.getDirection().name(),
                        e.getAmount(),
                        e.getBalanceAfter(),
                        e.getTransfer().getRemarks(),
                        e.getCreatedAt())).getContent(),
                rows.getNumber(), rows.getSize(), rows.getTotalElements(), rows.getTotalPages());
    }

    /** Someone else's account and a non-existent one give the SAME 404: no information leaks. */
    private Account findOwned(Long userId, String accountNo) {
        return accounts.findByAccountNoAndOwnerId(accountNo, userId)
                .orElseThrow(() -> ApiException.notFound("Account " + accountNo));
    }

    private AccountResponse toResponse(Account a) {
        return new AccountResponse(a.getAccountNo(), a.getOwner().getFullName(),
                a.getCurrency(), a.getBalance(), a.getStatus());
    }
}