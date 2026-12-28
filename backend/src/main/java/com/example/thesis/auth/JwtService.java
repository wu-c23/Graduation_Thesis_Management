package com.example.thesis.auth;

import com.example.thesis.dto.UserView;
import com.example.thesis.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * HS256 JWT 的签发与校验。密钥必须至少 32 字节，生产环境通过 JWT_SECRET 覆盖。
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMinutes;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-minutes:480}") long expirationMinutes
    ) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("app.jwt.secret 至少需要 32 字节");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes = expirationMinutes;
    }

    public String createToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(expirationMinutes * 60);
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim("realName", user.getRealName())
                .claim("role", user.getRole())
                .claim("tokenVersion", user.getTokenVersion() == null ? 0 : user.getTokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    public ParsedToken parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String role = claims.get("role", String.class);
            String username = claims.get("username", String.class);
            String realName = claims.get("realName", String.class);
            Number tokenVersion = claims.get("tokenVersion", Number.class);
            Long userId = Long.valueOf(claims.getSubject());
            if (userId <= 0 || role == null || username == null) {
                throw new JwtException("JWT 缺少必要声明");
            }
            return new ParsedToken(
                    new UserView(userId, username, realName == null ? username : realName, role),
                    tokenVersion == null ? 0 : tokenVersion.intValue()
            );
        } catch (NumberFormatException exception) {
            throw new JwtException("JWT 用户标识不合法", exception);
        }
    }

    public long getExpirationSeconds() {
        return expirationMinutes * 60;
    }

    public record ParsedToken(UserView user, int tokenVersion) {
    }
}
