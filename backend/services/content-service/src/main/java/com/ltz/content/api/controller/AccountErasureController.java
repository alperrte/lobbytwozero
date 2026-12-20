package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.application.service.AccountErasureService;
import com.ltz.content.infrastructure.security.TokenClaims;

/**
 * Auth'un hesap silme çağrısı (docs-auth/servis-sozlesmeleri.md §3.1). Gateway'de route edilmez. İmza, {@code typ},
 * {@code aud}, ömür ve {@code SCOPE_account:erase} güvenlik zincirinde denetlenir; burada ayrıca iki kural zorlanır:
 * çağıran tam olarak {@code svc:auth-service} olmalı ve token'ın {@code account_id} alanı yoldaki hesapla eşleşmelidir
 * (çalınan token başka hesabı silemez). {@code 204} yalnız silme transaction'ı tamamlandıktan sonra döner.
 */
@RestController
public class AccountErasureController {

	private final AccountErasureService erasureService;

	public AccountErasureController(AccountErasureService erasureService) {
		this.erasureService = erasureService;
	}

	/** Hesabın bu servisteki verisini siler (204). Çağıran ve hesap eşleşmesi burada, kapsam güvenlik zincirinde denetlenir. */
	@DeleteMapping(InternalApiPaths.ACCOUNT_ERASURE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void erase(@PathVariable UUID accountId, @AuthenticationPrincipal Jwt token) {
		// Kapsamı doğru bir servis token'ı yetmez: çağıran Auth olmalı ve token bu hesap için üretilmiş olmalıdır.
		if (!TokenClaims.AUTH_SERVICE_SUBJECT.equals(token.getSubject())
				|| !accountId.toString().equals(token.getClaimAsString(TokenClaims.ACCOUNT_ID))) {
			throw new AccessDeniedException("The service token is not valid for this erasure");
		}
		erasureService.erase(accountId);
	}
}
