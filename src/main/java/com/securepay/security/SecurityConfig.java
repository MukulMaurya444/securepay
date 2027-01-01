package com.securepay.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

    /** The signing key, built once from the Base64 secret in configuration. */
    @Bean
    SecretKey jwtSigningKey(JwtProperties props) {
        byte[] keyBytes = Base64.getDecoder().decode(props.secret());
        if (keyBytes.length < 32) {
            throw new IllegalStateException("securepay.jwt.secret must be at least 256 bits (32 bytes)");
        }
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    /** Creates and signs tokens (used at login / refresh). */
    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
    }

    /** Checks tokens on every request: signature, expiry, and issuer. */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey, JwtProperties props) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.issuer()));
        return decoder;
    }

    /** BCrypt with cost 10, the same format as the demo hashes in V3. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CSRF protection is for browser cookie sessions; a bearer-token API doesn't use cookies
                .csrf(csrf -> csrf.disable())
                // Never create server-side sessions: every request must carry its own token
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Let the H2 console (local only) display its pages inside frames
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                // TEMPORARY (Step 2): everything open. Step 4 replaces this with real rules.
                .authorizeHttpRequests(auth -> {
                    PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
                    auth
                            .requestMatchers(paths.matcher("/api/v1/auth/**")).permitAll()   // signup, login, refresh, logout
                            .requestMatchers(paths.matcher("/actuator/health")).permitAll()  // uptime checks
                            .requestMatchers(paths.matcher("/h2-console/**")).permitAll()    // local DB console (h2 profile only)
                            .requestMatchers(paths.matcher("/error")).permitAll()            // Spring's error page
                            .anyRequest().authenticated();                                   // everything else needs a valid JWT
                })
                // Read "Authorization: Bearer <JWT>" headers and validate them with the JwtDecoder above
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
        return http.build();
    }
}