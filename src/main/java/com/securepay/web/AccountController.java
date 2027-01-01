package com.securepay.web;

import com.securepay.service.AccountService;
import com.securepay.web.dto.Dtos.AccountResponse;
import com.securepay.web.dto.Dtos.PageResponse;
import com.securepay.web.dto.Dtos.StatementEntry;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    @GetMapping("/me")
    public List<AccountResponse> myAccounts(@AuthenticationPrincipal Jwt jwt) {
        return service.myAccounts(userId(jwt));
    }

    @GetMapping("/{accountNo}")
    public AccountResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String accountNo) {
        return service.getAccount(userId(jwt), accountNo);
    }

    @GetMapping("/{accountNo}/statement")
    public PageResponse<StatementEntry> statement(@AuthenticationPrincipal Jwt jwt,
                                                  @PathVariable String accountNo,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return service.statement(userId(jwt), accountNo, page, size);
    }

    /** The JWT's "sub" claim is the user id we put there in TokenService. */
    static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}