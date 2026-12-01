package org.sopt.global.security.authentication;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.sopt.global.code.ErrorBaseCode;
import org.sopt.global.code.ErrorCode;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@NullMarked
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final SecurityErrorResponder securityErrorResponder;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception
    ) throws IOException {
        Object attribute = request.getAttribute(
                JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE
        );

        ErrorBaseCode errorCode = attribute instanceof ErrorBaseCode code
                ? code
                : ErrorCode.UNAUTHORIZED;

        securityErrorResponder.write(response, errorCode);
    }
}
