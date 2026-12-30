package com.securepay.service;

import com.securepay.domain.Account;
import com.securepay.domain.AppUser;
import com.securepay.domain.AuditLog;
import com.securepay.domain.RefreshToken;
import com.securepay.error.ApiException;
import com.securepay.repository.AccountRepository;
import com.securepay.repository.AppUserRepository;
import com.securepay.repository.AuditLogRepository;
import com.securepay.repository.RefreshTokenRepository;
import com.securepay.security.JwtProperties;
import com.securepay.security.TokenService;
import com.securepay.web.dto.AuthDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    // A valid BCrypt hash used when the email doesn't exist, so "unknown email" takes as long as "wrong password".
    private static final String DUMMY_HASH = "$2b$10$E1QRU6WIExy1Jij5MHWwjemUmAo5PyJrHk5S5thdCvA4AaDTWur7O";

    private final AppUserRepository users;
    private final AccountRepository accounts;
    private final RefreshTokenRepository refreshTokens;
    private final AuditLogRepository audit;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final JwtProperties props;

    public AuthService(AppUserRepository users, AccountRepository accounts, RefreshTokenRepository refreshTokens,
                       AuditLogRepository audit, PasswordEncoder passwordEncoder, TokenService tokenService,
                       JwtProperties props) {
        this.users = users;
        this.accounts = accounts;
        this.refreshTokens = refreshTokens;
        this.audit = audit;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.props = props;
    }

    // ---------- signup ----------
    @Transactional
    public SignupResponse signup(SignupRequest req) {
        String email = normalize(req.email());
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists");
        }
        if (users.existsByMobile(req.mobile())) {
            throw new ApiException(HttpStatus.CONFLICT, "MOBILE_TAKEN", "An account with this mobile already exists");
        }

        AppUser user = users.save(new AppUser(
                req.fullName().trim(), email, req.mobile(), passwordEncoder.encode(req.password())));

        String accountNo = "SP" + accounts.nextAccountNumber().longValue();
        accounts.save(new Account(user, accountNo));

        audit.save(new AuditLog("user:" + user.getId(), "SIGNUP", "APP_USER",
                String.valueOf(user.getId()), "account=" + accountNo));

        return new SignupResponse(accountNo, user.getFullName(), issueTokens(user));
    }

    // ---------- login ----------
    @Transactional
    public AuthResponse login(LoginRequest req) {
        Optional<AppUser> found = users.findByEmail(normalize(req.email()));
        String storedHash = found.map(AppUser::getPasswordHash).orElse(null);

        // Always run BCrypt once, even for unknown emails (equal timing → no user enumeration).
        boolean passwordOk = passwordEncoder.matches(req.password(), storedHash != null ? storedHash : DUMMY_HASH);
        if (storedHash == null || !passwordOk) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect");
        }

        AppUser user = found.get();
        if (!user.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "USER_NOT_ACTIVE", "This user is not active");
        }

        audit.save(new AuditLog("user:" + user.getId(), "LOGIN", "APP_USER", String.valueOf(user.getId()), null));
        return issueTokens(user);
    }

    // ---------- refresh (with rotation + reuse detection) ----------
    // noRollbackFor: when reuse is detected we revoke all tokens AND return an error; the revocation must still commit.
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse refresh(RefreshRequest req) {
        Instant now = Instant.now();
        RefreshToken stored = refreshTokens.findByTokenHash(sha256(req.refreshToken()))
                .orElseThrow(AuthService::invalidRefreshToken);

        if (stored.getRevokedAt() != null) {
            // An already-used token came back: someone may have stolen it. Kill every session of this user.
            refreshTokens.revokeAllForUser(stored.getUser().getId(), now);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_REUSED",
                    "This session was revoked for safety. Please log in again");
        }
        if (stored.getExpiresAt().isBefore(now)) {
            throw invalidRefreshToken();
        }

        stored.revoke(now);                     // rotation: the old token can never be used again
        return issueTokens(stored.getUser());   // ...and a brand-new pair is issued
    }

    // ---------- logout ----------
    @Transactional
    public void logout(RefreshRequest req) {
        refreshTokens.findByTokenHash(sha256(req.refreshToken()))
                .filter(t -> t.getRevokedAt() == null)
                .ifPresent(t -> t.revoke(Instant.now()));
        // Always succeeds silently: we never reveal whether a token existed.
    }

    // ---------- helpers ----------
    private AuthResponse issueTokens(AppUser user) {
        TokenService.AccessToken access = tokenService.issueAccessToken(user.getId());

        byte[] bytes = new byte[32];            // 256 bits of randomness
        RANDOM.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant refreshExpiresAt = Instant.now().plus(props.refreshTokenTtl());

        refreshTokens.save(new RefreshToken(user, sha256(refreshToken), refreshExpiresAt));

        return new AuthResponse("Bearer", access.value(), access.expiresAt(), refreshToken, refreshExpiresAt);
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static ApiException invalidRefreshToken() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Refresh token is invalid or expired");
    }

    static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);   // never happens on a standard JVM
        }
    }
}