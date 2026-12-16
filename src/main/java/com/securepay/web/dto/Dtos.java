package com.securepay.web.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Request/response shapes for the API. Entities never leave the service layer:
 * that keeps internal IDs, version columns and lazy relations out of JSON.
 */
public final class Dtos {

    private Dtos() { }

    public record TransferRequest(
            @NotBlank @Pattern(regexp = "SP\\d{10}", message = "invalid account number")
            String fromAccountNo,

            @NotBlank @Pattern(regexp = "SP\\d{10}", message = "invalid account number")
            String toAccountNo,

            @NotNull @DecimalMin(value = "1.00") @DecimalMax(value = "200000.00", message = "per-transfer limit is 2,00,000")
            @Digits(integer = 17, fraction = 2)
            BigDecimal amount,

            @Size(max = 140)
            String remarks
    ) { }

    public record TransferResponse(
            String txnRef,
            String fromAccountNo,
            String toAccountNo,
            BigDecimal amount,
            String currency,
            String status,
            Instant createdAt,
            boolean replayed          // true = this Idempotency-Key was already processed
    ) { }

    public record AccountResponse(
            String accountNo,
            String holderName,
            String currency,
            BigDecimal balance,
            String status
    ) { }

    public record StatementEntry(
            String txnRef,
            String direction,
            BigDecimal amount,
            BigDecimal balanceAfter,
            String remarks,
            Instant createdAt
    ) { }

    public record PageResponse<T>(
            List<T> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) { }
}
