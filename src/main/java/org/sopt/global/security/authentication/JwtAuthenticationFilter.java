package org.sopt.global.security.authentication;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.sopt.domain.auth.code.AuthErrorCode;
import org.sopt.domain.auth.repository.AccessTokenBlacklistRepository;
import org.sopt.domain.auth.repository.SessionBlacklistRepository;
import org.sopt.domain.member.code.MemberErrorCode;
import org.sopt.domain.member.domain.entity.Member;
import org.sopt.domain.member.repository.MemberRepository;
import org.sopt.global.code.ErrorBaseCode;
import org.sopt.global.security.jwt.JwtProvider;
import org.sopt.global.security.jwt.JwtTokenPayload;
import org.sopt.global.security.jwt.JwtTokenType;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@NullMarked
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    public static final String AUTH_ERROR_ATTRIBUTE = "authErrorCode";

    private final JwtProvider jwtProvider;
    private final MemberRepository memberRepository;
    private final AccessTokenBlacklistRepository accessTokenBlacklistRepository;
    private final SessionBlacklistRepository sessionBlacklistRepository;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String token = resolveToken(request);

        if (token != null) {
            try {
                JwtTokenPayload payload = jwtProvider.getPayload(
                        token,
                        JwtTokenType.ACCESS
                );

                if (sessionBlacklistRepository.existsBySessionId(payload.sessionId())
                        || accessTokenBlacklistRepository.existByTokenId(payload.tokenId())) {
                    reject(request, AuthErrorCode.REVOKED_ACCESS_TOKEN);
                } else {
                    Member member = memberRepository
                            .findById(payload.memberId())
                            .orElse(null);

                    if (member == null) {
                        reject(request, AuthErrorCode.INVALID_ACCESS_TOKEN);
                    } else if (member.isDeleted()) {
                        reject(request, MemberErrorCode.MEMBER_WITHDRAWN);
                    } else {
                        SimpleGrantedAuthority authority =
                                new SimpleGrantedAuthority(member.getRole().name());

                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(
                                        member.getId(),
                                        null,
                                        List.of(authority)
                                );

                        SecurityContextHolder.getContext()
                                .setAuthentication(authentication);
                    }
                }
            } catch (ExpiredJwtException e) {
                reject(request, AuthErrorCode.EXPIRED_ACCESS_TOKEN);
            } catch (JwtException | IllegalArgumentException e) {
                reject(request, AuthErrorCode.INVALID_ACCESS_TOKEN);
            }
        }

        filterChain.doFilter(request, response);
    }

    private void reject(
            HttpServletRequest request,
            ErrorBaseCode errorCode
    ) {
        SecurityContextHolder.clearContext();
        request.setAttribute(AUTH_ERROR_ATTRIBUTE, errorCode);
    }

    private @Nullable String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length());
        }
        return null;
    }
}
