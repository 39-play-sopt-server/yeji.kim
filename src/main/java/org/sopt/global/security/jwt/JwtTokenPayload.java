package org.sopt.global.security.jwt;

import java.time.Instant;

public record JwtTokenPayload(
        Long memberId,
        String tokenId,
        String sessionId,
        Instant expiresAt
) {
}
