package com.securepay.web;

import com.securepay.error.ApiException;
import com.securepay.service.TransferService;
import com.securepay.web.dto.Dtos.TransferRequest;
import com.securepay.web.dto.Dtos.TransferResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    /**
     * The client generates a UUID per payment attempt and sends it as Idempotency-Key.
     * On retry it sends the SAME key, so the server returns the original result instead of paying again.
     * 201 = new transfer created, 200 = replay of an earlier one.
     */
    @PostMapping
    public ResponseEntity<TransferResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                   @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                   @Valid @RequestBody TransferRequest request) {
        if (idempotencyKey.isBlank() || idempotencyKey.length() > 64) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must be 1-64 chars");
        }
        TransferResponse res = service.transfer(request, idempotencyKey, AccountController.userId(jwt));
        return ResponseEntity.status(res.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(res);
    }
}
