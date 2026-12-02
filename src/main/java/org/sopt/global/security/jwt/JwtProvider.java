package org.sopt.global.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtProvider {

    private static final String TOKEN_TYPE_CLAIM = "tokenType";
    private static final String SESSION_ID_CLAIM = "sessionId";

    private final SecretKey secretKey;
    private final long accessTokenExpiration;
    private final long refreshTokenExpiration;
    private final JwtParser accessTokenParser;
    private final JwtParser refreshTokenParser;

    public JwtProvider(
            SecretKey secretKey,
            @Value("${jwt.access-token-expiration}") long accessTokenExpiration,
            @Value("${jwt.refresh-token-expiration}") long refreshTokenExpiration
    ) {
        this.secretKey = secretKey;
        this.accessTokenExpiration = accessTokenExpiration;
        this.refreshTokenExpiration = refreshTokenExpiration;
        this.accessTokenParser = Jwts.parser()
                .verifyWith(secretKey)
                .require(TOKEN_TYPE_CLAIM, JwtTokenType.ACCESS.name())
                .build();

        this.refreshTokenParser = Jwts.parser()
                .verifyWith(secretKey)
                .require(TOKEN_TYPE_CLAIM, JwtTokenType.REFRESH.name())
                .build();
    }

    public JwtToken createAccessToken(Long memberId, String sessionId) {
        return createToken(
                memberId,
                sessionId,
                JwtTokenType.ACCESS,
                accessTokenExpiration
        );
    }

    public JwtToken createRefreshToken(Long memberId, String sessionId) {
        return createToken(
                memberId,
                sessionId,
                JwtTokenType.REFRESH,
                refreshTokenExpiration
        );
    }

    public JwtTokenPayload getPayload(
            String token,
            JwtTokenType expectedType
    ) {
        JwtParser parser = switch (expectedType) {
            case ACCESS -> accessTokenParser;
            case REFRESH -> refreshTokenParser;
        };

        Claims claims = parser
                .parseSignedClaims(token)
                .getPayload();

        String sessionId = claims.get(SESSION_ID_CLAIM, String.class);

        if (!StringUtils.hasText(claims.getId()) || claims.getExpiration() == null) {
            throw new MalformedJwtException("필수 토큰 정보가 없습니다.");
        }

        long memberId;
        try {
            memberId = Long.parseLong(claims.getSubject());
        } catch (NumberFormatException e) {
            throw new MalformedJwtException("회원 ID가 올바르지 않습니다.");
        }

        if (memberId <= 0) {
            throw new MalformedJwtException("회원 ID가 올바르지 않습니다.");
        }

        if (!StringUtils.hasText(sessionId)) {
            throw new MalformedJwtException("로그인 세션 정보가 없습니다.");
        }

        return new JwtTokenPayload(
                memberId,
                claims.getId(),
                sessionId,
                claims.getExpiration().toInstant()
        );
    }

    private JwtToken createToken(
            Long memberId,
            String sessionId,
            JwtTokenType tokenType,
            long expirationMillis
    ) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(expirationMillis);

        String token = Jwts.builder()
                .subject(String.valueOf(memberId))
                .id(UUID.randomUUID().toString())
                .claim(TOKEN_TYPE_CLAIM, tokenType.name())
                .claim(SESSION_ID_CLAIM, sessionId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(secretKey)
                .compact();

        return new JwtToken(token, expiresAt);
    }
}
