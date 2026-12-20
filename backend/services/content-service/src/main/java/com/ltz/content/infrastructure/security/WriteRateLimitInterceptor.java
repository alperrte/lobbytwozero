package com.ltz.content.infrastructure.security;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Kullanıcı uçlarındaki yazma isteklerine kullanıcı başına sınır (docs/SECURITY.md §12). İşlem sınıfları: görsel
 * yükleme (saatlik), dış servise doğrulama yaptıran bağlama istekleri (oyun, etkinlik), yönetici yazmaları ve diğer bütün
 * yazmalar. Her istek tek sınıfta sayılır. Güvenlik zincirinden sonra çalışır (kimliksiz istek buraya ulaşmaz); iç uçlar
 * ({@code /internal/**}) kapsam dışıdır. Yeni içerik oluşturma ayrıca veritabanındaki saatlik ve taslak kotasına bağlıdır.
 */
@Component
public class WriteRateLimitInterceptor implements HandlerInterceptor, WebMvcConfigurer {

	/** Durum değiştirmeyen yöntemler; sayılmaz. */
	private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

	private final WriteRateLimiter limiter;
	private final WriteRateLimiter.Rule imageUpload;
	private final WriteRateLimiter.Rule linkCheck;
	private final WriteRateLimiter.Rule adminWrite;
	private final WriteRateLimiter.Rule write;

	/**
	 * Sınırlar {@code ltz.content.rate-limit.*} ayarlarından gelir: görsel yükleme saatte, diğerleri dakikada sayılır
	 * (pencere süreleri koda sabittir).
	 */
	public WriteRateLimitInterceptor(
			@Value("${ltz.content.rate-limit.image-uploads-per-hour:30}") int imageUploadsPerHour,
			@Value("${ltz.content.rate-limit.link-checks-per-minute:20}") int linkChecksPerMinute,
			@Value("${ltz.content.rate-limit.admin-writes-per-minute:120}") int adminWritesPerMinute,
			@Value("${ltz.content.rate-limit.writes-per-minute:60}") int writesPerMinute) {
		this.limiter = new WriteRateLimiter(Clock.systemUTC());
		this.imageUpload = new WriteRateLimiter.Rule("image-upload", imageUploadsPerHour, Duration.ofHours(1));
		this.linkCheck = new WriteRateLimiter.Rule("link-check", linkChecksPerMinute, Duration.ofMinutes(1));
		this.adminWrite = new WriteRateLimiter.Rule("admin-write", adminWritesPerMinute, Duration.ofMinutes(1));
		this.write = new WriteRateLimiter.Rule("write", writesPerMinute, Duration.ofMinutes(1));
	}

	/** Yalnız kullanıcı uçlarına ({@code /api/v1/content/**}) bağlanır; {@code /internal/**} kapsam dışıdır. */
	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(this).addPathPatterns("/api/v1/content/**");
	}

	/**
	 * Yazma isteğini kullanıcının ilgili sınıfında sayar; sınır aşıldıysa {@code WriteRateLimitExceededException} fırlar (429).
	 * Okuma yöntemleri ve JWT'siz (anonim) istekler sayılmaz. Sayaç anahtarı JWT'nin {@code sub} değeridir (hesap kimliği).
	 */
	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (!SAFE_METHODS.contains(request.getMethod())
				&& SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
			limiter.acquire(UUID.fromString(token.getToken().getSubject()), ruleFor(request, token));
		}
		return true;
	}

	/**
	 * İsteğin işlem sınıfını seçer; her istek tek sınıfta sayılır. Sıra önemlidir: önce yol özelinde pahalı işlemler (görsel
	 * yükleme, oyun/etkinlik bağlama: dış servise doğrulama çağrısı yaptırır), sonra rol (ADMIN daha yüksek yönetim sınırı),
	 * en sonda genel yazma sınırı.
	 */
	private WriteRateLimiter.Rule ruleFor(HttpServletRequest request, JwtAuthenticationToken token) {
		String path = request.getRequestURI();
		if ("POST".equals(request.getMethod()) && path.endsWith("/images")) {
			return imageUpload;
		}
		if ("PUT".equals(request.getMethod()) && (path.endsWith("/game") || path.endsWith("/event"))) {
			return linkCheck;
		}
		List<String> roles = token.getToken().getClaimAsStringList(TokenClaims.ROLES);
		return roles != null && roles.contains(TokenClaims.ADMIN_ROLE) ? adminWrite : write;
	}
}
