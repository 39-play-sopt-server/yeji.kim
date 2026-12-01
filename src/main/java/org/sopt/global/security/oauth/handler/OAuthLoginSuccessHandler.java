package org.sopt.global.security.oauth.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.sopt.domain.auth.code.AuthErrorCode;
import org.sopt.domain.auth.dto.response.AuthTokensResponse;
import org.sopt.domain.auth.exception.AuthValidationException;
import org.sopt.domain.auth.service.AuthService;
import org.sopt.global.exception.BusinessException;
import org.sopt.global.security.cookie.RefreshTokenCookieProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;


@Component
@NullMarked
@RequiredArgsConstructor
public class OAuthLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final AuthService authService;
    private final RefreshTokenCookieProvider refreshTokenCookieProvider;

    @Value("${app.oauth.success-redirect-uri}")
    private String successRedirectUri;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");

        try {
            OAuth2AuthenticationToken oauthToken = (OAuth2AuthenticationToken) authentication;

            var principal = oauthToken.getPrincipal();

            if (principal == null) {
                throw new AuthValidationException(
                        AuthErrorCode.INVALID_SOCIAL_USER_INFO
                );
            }

            AuthTokensResponse tokens = authService.socialLogin(
                    oauthToken.getAuthorizedClientRegistrationId(),
                    principal.getAttributes()
            );

            ResponseCookie cookie = refreshTokenCookieProvider.create(tokens.refreshToken());
            response.addHeader(
                    HttpHeaders.SET_COOKIE,
                    cookie.toString()
            );
            response.setStatus(HttpServletResponse.SC_FOUND);
            response.setHeader(HttpHeaders.LOCATION, successRedirectUri);
        } catch (BusinessException e) {
            response.setStatus(e.getErrorCode().getHttpStatus().value());
        } catch (OAuth2AuthenticationException e) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        } finally {
            SecurityContextHolder.clearContext();

            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
        }
    }
}
