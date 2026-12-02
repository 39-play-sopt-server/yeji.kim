package org.sopt.domain.auth.exception;

import org.sopt.domain.auth.code.AuthErrorCode;
import org.sopt.global.exception.BusinessException;

public class TokenReissueException extends BusinessException {

    public TokenReissueException() {
        super(AuthErrorCode.TOKEN_REISSUE_FAILED);
    }
}
