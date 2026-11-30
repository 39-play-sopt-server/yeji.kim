package org.sopt.global.security.cookie;

import lombok.RequiredArgsConstructor;
import org.sopt.global.config.AuthCookieProperties;
import org.sopt.global.security.jwt.JwtToken;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public class RefreshTokenCookieProvider {

    private final AuthCookieProperties properties;

    public ResponseCookie create(JwtToken refreshToken) {
        Duration maxAge = Duration.between(
                Instant.now(),
                refreshToken.expiresAt()
        );

        if (maxAge.isNegative()) {
            maxAge = Duration.ZERO;
        }

        return buildCookie(refreshToken.value(), maxAge);
    }

    public ResponseCookie expire() {
        return buildCookie("", Duration.ZERO);
    }

    private ResponseCookie buildCookie(String value, Duration maxAge) {
        return ResponseCookie.from("refreshToken", value)
                .httpOnly(true)
                .secure(properties.secure())
                .sameSite(properties.sameSite())
                .path("/auth")
                .maxAge(maxAge)
                .build();
    }
}
