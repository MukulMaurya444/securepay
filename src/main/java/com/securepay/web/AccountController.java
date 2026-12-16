package com.securepay.web;

import com.securepay.service.AccountService;
import com.securepay.web.dto.Dtos.AccountResponse;
import com.securepay.web.dto.Dtos.PageResponse;
import com.securepay.web.dto.Dtos.StatementEntry;
import org.springframework.web.bind.annotation.*;

// Phase 2 adds JWT auth; until then anyone can read any account (fine for local learning only).
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    @GetMapping("/{accountNo}")
    public AccountResponse get(@PathVariable String accountNo) {
        return service.getAccount(accountNo);
    }

    @GetMapping("/{accountNo}/statement")
    public PageResponse<StatementEntry> statement(@PathVariable String accountNo,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return service.statement(accountNo, page, size);
    }
}
