package com.securepay.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Typed view of the "securepay.jwt" section in application.yml. */
@ConfigurationProperties(prefix = "securepay.jwt")
public record JwtProperties(
        String secret,            // Base64 key used to sign tokens (HMAC-SHA256)
        String issuer,            // value of the "iss" claim
        Duration accessTokenTtl,  // e.g. 15 minutes
        Duration refreshTokenTtl  // e.g. 7 days
) { }