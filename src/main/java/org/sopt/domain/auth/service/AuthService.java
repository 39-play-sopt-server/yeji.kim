package org.sopt.domain.auth.service;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sopt.domain.auth.code.AuthErrorCode;
import org.sopt.domain.auth.domain.entity.AccessTokenBlacklist;
import org.sopt.domain.auth.domain.entity.RefreshToken;
import org.sopt.domain.auth.dto.response.AuthTokensResponse;
import org.sopt.domain.auth.dto.response.SocialMemberResponse;
import org.sopt.domain.auth.exception.AuthValidationException;
import org.sopt.domain.auth.exception.InvalidRefreshTokenException;
import org.sopt.domain.auth.exception.TokenReissueException;
import org.sopt.domain.auth.repository.AccessTokenBlacklistRepository;
import org.sopt.domain.auth.repository.RefreshTokenRepository;
import org.sopt.domain.auth.repository.SessionBlacklistRepository;
import org.sopt.domain.member.domain.entity.Member;
import org.sopt.domain.member.exception.MemberWithdrawnException;
import org.sopt.domain.member.repository.MemberRepository;
import org.sopt.global.security.jwt.JwtProvider;
import org.sopt.global.security.jwt.JwtTokenPayload;
import org.sopt.global.security.jwt.JwtTokenType;
import org.sopt.global.security.oauth.SocialMemberMapper;
import org.springframework.dao.DataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccessTokenBlacklistRepository accessTokenBlacklistRepository;
    private final SocialMemberService socialMemberService;
    private final List<SocialMemberMapper> socialMemberMappers;
    private final SessionBlacklistRepository sessionBlacklistRepository;

    @Transactional
    public Long signup(String name, String email, String password) {
        if (memberRepository.existsByEmail(email)) {
            throw new AuthValidationException(AuthErrorCode.EMAIL_ALREADY_EXISTS);
        }

        Member member = new Member(name, email, passwordEncoder.encode(password));
        return memberRepository.save(member).getId();
    }

    @Transactional
    public AuthTokensResponse login(String email, String password) {
        Member member = memberRepository.findByEmail(email)
                .orElseThrow(() -> new AuthValidationException(AuthErrorCode.INVALID_CREDENTIALS));

        if (member.getPassword() == null
                || !passwordEncoder.matches(password, member.getPassword())) {
            throw new AuthValidationException(AuthErrorCode.INVALID_CREDENTIALS);
        }

        if (member.isDeleted()) {
            throw new MemberWithdrawnException();
        }

        return issueTokens(member.getId());
    }

    @Transactional
    public AuthTokensResponse refresh(String token) {
        try {
            return reissueTokens(token);
        } catch (DataAccessException e) {
            log.error(AuthErrorCode.TOKEN_REISSUE_FAILED.getMessage(), e);
            throw new TokenReissueException();
        }
    }

    @Transactional
    public void logout(String accessToken, String refreshToken) {
        JwtTokenPayload payload;

        try {
            payload = jwtProvider.getPayload(accessToken, JwtTokenType.ACCESS);
        } catch (ExpiredJwtException e) {
            logoutWithRefreshToken(refreshToken);
            return;
        } catch (JwtException | IllegalArgumentException e) {
            throw new AuthValidationException(AuthErrorCode.INVALID_ACCESS_TOKEN);
        }

        memberRepository.findWithLockById(payload.memberId())
                .orElseThrow(() -> new AuthValidationException(AuthErrorCode.INVALID_ACCESS_TOKEN));

        if (!accessTokenBlacklistRepository.existByTokenId(payload.tokenId())) {
            accessTokenBlacklistRepository.save(
                    new AccessTokenBlacklist(payload.tokenId(), payload.expiresAt())
            );
        }

        sessionBlacklistRepository.save(payload.sessionId());
        revokeRefreshToken(refreshToken, payload.memberId());
    }

    @Transactional
    public AuthTokensResponse socialLogin(
            String registrationId,
            Map<String, Object> attributes
    ) {
        SocialMemberMapper mapper = socialMemberMappers.stream()
                .filter(candidate -> candidate.supports(registrationId))
                .findFirst()
                .orElseThrow(() -> new AuthValidationException(
                        AuthErrorCode.UNSUPPORTED_OAUTH_PROVIDER
                ));

        SocialMemberResponse memberResponse = mapper.map(attributes);

        Long memberId = socialMemberService.findOrCreateMember(memberResponse);

        return issueTokens(memberId);
    }

    private AuthTokensResponse issueTokens(Long memberId) {
        AuthTokensResponse tokens = createTokens(memberId);
        refreshTokenRepository.save(toRefreshToken(tokens));
        return tokens;
    }

    private AuthTokensResponse createTokens(Long memberId) {
        return createTokens(memberId, UUID.randomUUID().toString());
    }

    private AuthTokensResponse createTokens(Long memberId, String sessionId) {
        return new AuthTokensResponse(
                jwtProvider.createAccessToken(memberId, sessionId),
                jwtProvider.createRefreshToken(memberId, sessionId)
        );
    }

    private RefreshToken toRefreshToken(AuthTokensResponse tokens) {
        JwtTokenPayload payload = jwtProvider.getPayload(
                tokens.refreshToken().value(),
                JwtTokenType.REFRESH
        );

        return new RefreshToken(
                payload.tokenId(),
                payload.memberId(),
                payload.expiresAt()
        );
    }

    private AuthTokensResponse reissueTokens(String token) {
        JwtTokenPayload payload;

        try {
            payload = jwtProvider.getPayload(token, JwtTokenType.REFRESH);
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidRefreshTokenException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }

        RefreshToken storedToken = refreshTokenRepository
                .findByMemberIdAndTokenId(
                        payload.memberId(),
                        payload.tokenId()
                )
                .orElseThrow(() -> new InvalidRefreshTokenException(
                        AuthErrorCode.INVALID_REFRESH_TOKEN
                ));

        if (!storedToken.memberId().equals(payload.memberId()) || !storedToken.expiresAt().isAfter(Instant.now())) {
            throw new InvalidRefreshTokenException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }

        Member member = memberRepository.findById(payload.memberId())
                .orElseThrow(() -> new InvalidRefreshTokenException(
                        AuthErrorCode.INVALID_REFRESH_TOKEN
                ));

        if (member.isDeleted()) {
            throw new MemberWithdrawnException();
        }

        AuthTokensResponse tokens = createTokens(
                member.getId(),
                payload.sessionId()
        );

        boolean rotated = refreshTokenRepository.rotate(
                storedToken,
                toRefreshToken(tokens),
                payload.sessionId()
        );

        if (!rotated) {
            throw new InvalidRefreshTokenException(
                    AuthErrorCode.INVALID_REFRESH_TOKEN
            );
        }

        return tokens;
    }

    private void revokeRefreshToken(String token, Long memberId) {
        if (!StringUtils.hasText(token)) {
            return;
        }

        JwtTokenPayload payload;

        try {
            payload = jwtProvider.getPayload(token, JwtTokenType.REFRESH);
        } catch (JwtException | IllegalArgumentException e) {
            return;
        }

        if (!payload.memberId().equals(memberId)) {
            throw new InvalidRefreshTokenException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }

        refreshTokenRepository.findByMemberIdAndTokenId(
                        payload.memberId(),
                        payload.tokenId()
                )
                .ifPresent(refreshToken -> {
                    if (!refreshToken.memberId().equals(memberId)) {
                        throw new InvalidRefreshTokenException(AuthErrorCode.INVALID_REFRESH_TOKEN);
                    }

                    refreshTokenRepository.delete(refreshToken);
                });
    }

    private void logoutWithRefreshToken(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            return;
        }

        JwtTokenPayload payload;

        try {
            payload = jwtProvider.getPayload(
                    refreshToken,
                    JwtTokenType.REFRESH
            );
        } catch (ExpiredJwtException e) {
            return;
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidRefreshTokenException(
                    AuthErrorCode.INVALID_REFRESH_TOKEN
            );
        }

        memberRepository.findWithLockById(payload.memberId())
                .orElseThrow(() -> new InvalidRefreshTokenException(
                        AuthErrorCode.INVALID_REFRESH_TOKEN
                ));

        sessionBlacklistRepository.save(payload.sessionId());
        revokeRefreshToken(refreshToken, payload.memberId());
    }
}
