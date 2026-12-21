package com.securepay.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class TokenServiceTest {

    @Autowired TokenService tokenService;
    @Autowired JwtDecoder jwtDecoder;

    @Test
    void issuedTokenDecodesWithCorrectClaims() {
        TokenService.AccessToken token = tokenService.issueAccessToken(2L);

        Jwt jwt = jwtDecoder.decode(token.value());

        assertThat(jwt.getSubject()).isEqualTo("2");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("securepay");
        assertThat(jwt.getExpiresAt()).isEqualTo(token.expiresAt().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = tokenService.issueAccessToken(2L).value();
        // Change one character in the signature part (after the last dot)
        int last = token.length() - 1;
        String tampered = token.substring(0, last) + (token.charAt(last) == 'A' ? 'B' : 'A');

        assertThatThrownBy(() -> jwtDecoder.decode(tampered)).isInstanceOf(JwtException.class);
    }
}