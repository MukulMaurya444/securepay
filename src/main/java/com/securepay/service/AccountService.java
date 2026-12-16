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

@Service
@Transactional(readOnly = true)
public class AccountService {

    private final AccountRepository accounts;
    private final LedgerEntryRepository ledger;

    public AccountService(AccountRepository accounts, LedgerEntryRepository ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    public AccountResponse getAccount(String accountNo) {
        Account a = find(accountNo);
        return new AccountResponse(a.getAccountNo(), a.getOwner().getFullName(),
                a.getCurrency(), a.getBalance(), a.getStatus());
    }

    public PageResponse<StatementEntry> statement(String accountNo, int page, int size) {
        Account a = find(accountNo);
        int safeSize = Math.min(Math.max(size, 1), 100);   // never let a client ask for 1M rows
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

    private Account find(String accountNo) {
        return accounts.findByAccountNo(accountNo)
                .orElseThrow(() -> ApiException.notFound("Account " + accountNo));
    }
}
