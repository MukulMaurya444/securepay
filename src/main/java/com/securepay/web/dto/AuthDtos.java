package com.securepay.web.dto;

import jakarta.validation.constraints.*;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() { }

    public record SignupRequest(
            @NotBlank @Size(max = 100)
            String fullName,

            @NotBlank @Email @Size(max = 150)
            String email,

            @NotBlank @Pattern(regexp = "[6-9]\\d{9}", message = "must be a 10-digit Indian mobile number")
            String mobile,

            // 8–72 chars, at least one letter and one digit. 72 = BCrypt's input limit.
            @NotBlank @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$",
                    message = "must be 8-72 characters with at least one letter and one digit")
            String password
    ) { }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) { }

    public record RefreshRequest(
            @NotBlank String refreshToken
    ) { }

    public record AuthResponse(
            String tokenType,              // always "Bearer"
            String accessToken,
            Instant accessTokenExpiresAt,
            String refreshToken,
            Instant refreshTokenExpiresAt
    ) { }

    public record SignupResponse(
            String accountNo,
            String fullName,
            AuthResponse tokens
    ) { }
}