package org.sopt.domain.auth.code;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.sopt.global.code.ErrorBaseCode;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AuthErrorCode implements ErrorBaseCode {

    INVALID_ACCESS_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 Access Token입니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 Refresh Token입니다."),
    INVALID_SOCIAL_USER_INFO(HttpStatus.UNAUTHORIZED, "소셜 로그인 사용자 정보가 올바르지 않습니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    EXPIRED_ACCESS_TOKEN(HttpStatus.UNAUTHORIZED, "만료된 Access Token입니다."),
    REVOKED_ACCESS_TOKEN(HttpStatus.UNAUTHORIZED, "로그아웃된 Access Token입니다."),
    EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
    TOKEN_REISSUE_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "토큰 재발급을 완료하지 못했습니다. 다시 로그인해주세요."),
    UNSUPPORTED_OAUTH_PROVIDER(HttpStatus.BAD_REQUEST, "지원하지 않는 소셜 로그인 플랫폼입니다.");


    private final HttpStatus httpStatus;
    private final String message;
}
