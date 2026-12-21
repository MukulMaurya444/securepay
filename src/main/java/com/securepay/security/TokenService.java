package com.securepay.security;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class TokenService {

    public record AccessToken(String value, Instant expiresAt) { }

    private final JwtEncoder encoder;
    private final JwtProperties props;

    public TokenService(JwtEncoder encoder, JwtProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    /** Creates a signed, short-lived JWT whose subject is the user's id. */
    public AccessToken issueAccessToken(Long userId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(props.accessTokenTtl());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.issuer())        // "iss": who created the token
                .subject(String.valueOf(userId)) // "sub": who the token is about
                .issuedAt(now)                 // "iat"
                .expiresAt(expiresAt)          // "exp": rejected after this moment
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build(); // "alg":"HS256"
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(token, expiresAt);
    }
}