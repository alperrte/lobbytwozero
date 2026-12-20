package com.ltz.community.infrastructure.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Spring Security hatalarını (401/403) sabit içerikli ProblemDetail (RFC 9457) gövdesiyle döndürür. */
@Component
public class ProblemDetailSecurityHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

	/** Kimlik eksik ya da geçersizken dönen 401 ayrıntı metni (GlobalExceptionHandler ile aynı). */
	private static final String AUTHENTICATION_REQUIRED = "Authentication is required.";

	/** Kimliksiz ya da geçersiz token'lı istek: 401 (token ayrıntısı yanıta yazılmaz). */
	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		write(response, HttpStatus.UNAUTHORIZED, AUTHENTICATION_REQUIRED);
	}

	/** Yetkisiz istek: 403; Authorization başlığı olmayan CSRF reddi ise kimliksiz sayılıp 401 döner. */
	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response,
			AccessDeniedException accessDeniedException) throws IOException {
		// Kimlik bilgisi göndermeyen yazma isteği CSRF filtresine takılsa da kimliksiz (401) sayılır.
		if (accessDeniedException instanceof CsrfException && request.getHeader(HttpHeaders.AUTHORIZATION) == null) {
			write(response, HttpStatus.UNAUTHORIZED, AUTHENTICATION_REQUIRED);
			return;
		}
		write(response, HttpStatus.FORBIDDEN, "Access is denied.");
	}

	/** Sabit ayrıntı metinleriyle RFC 9457 gövdesini elle yazar; metinler sabit olduğundan JSON kaçışı gerekmez. */
	private void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + status.getReasonPhrase()
				+ "\",\"status\":" + status.value() + ",\"detail\":\"" + detail + "\"}");
	}
}
