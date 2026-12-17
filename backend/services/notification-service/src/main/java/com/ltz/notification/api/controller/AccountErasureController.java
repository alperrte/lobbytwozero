package com.ltz.notification.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.notification.application.service.AccountErasureService;
import com.ltz.notification.infrastructure.security.TokenClaims;

import lombok.RequiredArgsConstructor;

/** Auth → Notification hesap verisi silme (iç uç). Çağıran Auth olmalı ve token yoldaki hesaba bağlı olmalıdır. */
@RestController
@RequiredArgsConstructor
public class AccountErasureController {

    private final AccountErasureService erasure;

    @DeleteMapping("/internal/v1/accounts/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void erase(@PathVariable UUID accountId, @AuthenticationPrincipal Jwt token) {
        boolean fromAuth = TokenClaims.AUTH_SERVICE_SUBJECT.equals(token.getSubject());
        boolean boundToThisAccount = accountId.toString().equals(token.getClaimAsString(TokenClaims.ACCOUNT_ID));
        if (!fromAuth || !boundToThisAccount) {
            throw new AccessDeniedException("Service token is not valid for this erasure");
        }
        erasure.erase(accountId);
    }
}
