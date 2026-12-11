package com.marketplace.identity.infrastructure;

import com.marketplace.identity.application.AccessTokenIssuer;
import com.marketplace.identity.application.AccessTokenParser;
import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.identity.domain.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** HS256 access tokens: short lived, stateless, revoked only by expiry (ADR-004). */
@Component
public class JwtService implements AccessTokenIssuer, AccessTokenParser {

    private final SecretKey key;
    private final String issuer;
    private final long ttlSeconds;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.issuer:marketplace}") String issuer,
                      @Value("${app.jwt.access-ttl-seconds:900}") long ttlSeconds) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
        this.ttlSeconds = ttlSeconds;
    }

    @Override
    public IssuedToken issue(Account account, Instant now) {
        List<String> roles = account.roles().stream().map(Enum::name).sorted().toList();
        String token = Jwts.builder()
                .issuer(issuer)
                .subject(account.id().toString())
                .claim("email", account.email())
                .claim("roles", roles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .id(UUID.randomUUID().toString())
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, ttlSeconds);
    }

    @Override
    public Optional<AuthenticatedUser> parse(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser().verifyWith(key).requireIssuer(issuer).build()
                    .parseSignedClaims(token).getPayload();
            return Optional.of(new AuthenticatedUser(UUID.fromString(claims.getSubject()),
                    claims.get("email", String.class), roles(claims.get("roles"))));
        } catch (JwtException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private static Set<Role> roles(Object claim) {
        Set<Role> roles = EnumSet.of(Role.USER);
        if (claim instanceof List<?> values) {
            values.stream().map(Object::toString).map(Role::valueOf).forEach(roles::add);
        }
        return roles;
    }
}
