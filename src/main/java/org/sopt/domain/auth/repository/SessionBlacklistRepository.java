package org.sopt.domain.auth.repository;

public interface SessionBlacklistRepository {

    void save(String sessionId);

    boolean existsBySessionId(String sessionId);
}
