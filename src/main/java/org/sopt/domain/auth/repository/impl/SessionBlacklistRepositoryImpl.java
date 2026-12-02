package org.sopt.domain.auth.repository.impl;

import org.sopt.domain.auth.repository.SessionBlacklistRepository;
import org.sopt.global.redis.RedisHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.time.Duration;

@Repository
public class SessionBlacklistRepositoryImpl implements SessionBlacklistRepository {

    private static final String KEY_PREFIX = "auth:session:blacklist:";

    private final RedisHandler redisHandler;
    private final Duration ttl;

    public SessionBlacklistRepositoryImpl(
            RedisHandler redisHandler,

            @Value("${jwt.access-token-expiration}")
            long accessTokenExpiration,
            @Value("${jwt.refresh-token-expiration}")
            long refreshTokenExpiration
    ) {
        this.redisHandler = redisHandler;
        this.ttl = Duration.ofMillis(
                Math.max(accessTokenExpiration, refreshTokenExpiration)
        );
    }

    @Override
    public void save(String sessionId) {
        redisHandler.set(key(sessionId), "revoked", ttl);
    }

    @Override
    public boolean existsBySessionId(String sessionId) {
        return redisHandler.exists(key(sessionId));
    }

    static String key(String sessionId) {
        return KEY_PREFIX + sessionId;
    }
}
