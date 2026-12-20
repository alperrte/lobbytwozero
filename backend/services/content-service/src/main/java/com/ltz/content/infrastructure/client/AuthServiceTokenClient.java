package com.ltz.content.infrastructure.client;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Content'in diğer servislere giderken kullandığı servis token'ını Auth'tan alır (client-credentials,
 * {@code POST /internal/v1/service-tokens}; gövde: istemci kimliği, gizli anahtar ve hedef servis adı). Tüketiciler:
 * {@link AdminEventClient}, {@link NotificationEventClient} ve {@link GameIdentityDecisionClient}.
 *
 * <p>Başarısızlık "token yok" demektir (boş {@link Optional}); çağıran fail-closed davranır, yani çağrıyı hiç yapmaz.
 * Token hedef (aud) ve kapsam çiftine göre bellekte tutulur ve yalnız süresi dolmadan önce yeniden kullanılır; yanıtın
 * kapsamı beklenenle eşleşmezse token atılır. Gizli anahtar ({@code AUTH_CONTENT_SERVICE_CLIENT_SECRET}) ve token günlüğe
 * yazılmaz; yeniden deneme yoktur (outbox ve çağıran servisler zaten kendi döngüsünde dener). Gizli anahtar tanımsızsa
 * istemci kapalıdır ve hiçbir istek atılmaz.
 */
@Component
public class AuthServiceTokenClient {

	private static final Logger LOG = LoggerFactory.getLogger(AuthServiceTokenClient.class);
	/**
	 * Geçerli hedef servis adı: küçük harf, rakam ve tire, en çok 32 karakter. Çağıranlar sabit adlar verir; desen,
	 * beklenmedik bir değerin Auth'a {@code aud} olarak gönderilmesini ve önbellek anahtarına karışmasını önler.
	 */
	private static final Pattern AUDIENCE_PATTERN = Pattern.compile("^[a-z0-9-]{1,32}$");
	/** Auth'un verdiği servis token'ı en fazla bu kadar saniye yaşayabilir (D4 sözleşmesi); daha uzun ömürlü yanıt reddedilir. */
	private static final long MAX_TTL_SECONDS = 60;
	/** Önbellek, token bitmeden bu kadar önce yenilenir; alıcıdaki 30 sn saat toleransına yaslanılmaz. */
	private static final Duration RENEW_MARGIN = Duration.ofSeconds(10);

	/** Auth'un yanıtı; bilinmeyen alanlar yok sayılır. {@code scope} boşlukla ayrılmış kapsam listesidir. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	record TokenResponse(String accessToken, String tokenType, Long expiresIn, String scope) {
	}

	/** Auth'a giden client-credentials isteği: kim (clientId + secret) hangi hedef için (audience) token istiyor. */
	record TokenRequest(String clientId, String clientSecret, String audience) {
	}

	private final RestClient client;
	private final String tokenPath;
	private final String clientId;
	private final String clientSecret;
	private final Clock clock;
	/** Anahtar {@code "<aud> <kapsam>"}; yalnız {@link #token} içinde ve senkron erişilir, bu yüzden düz HashMap yeterlidir. */
	private final Map<String, Cached> cache = new HashMap<>();

	/** Üretim kurucusu: ayarlar {@code ltz.content.auth.*} özelliklerinden gelir, saat UTC sistem saatidir. */
	@Autowired
	public AuthServiceTokenClient(RestClient.Builder builder, @Value("${ltz.content.auth.base-url:}") String baseUrl,
			@Value("${ltz.content.auth.service-token-path:/internal/v1/service-tokens}") String tokenPath,
			@Value("${ltz.content.auth.client-id:content-service}") String clientId,
			@Value("${ltz.content.auth.client-secret:}") String clientSecret) {
		this(builder, baseUrl, tokenPath, clientId, clientSecret, Clock.systemUTC());
	}

	/** Test kurucusu: saat dışarıdan verilir. Auth adresi boşsa {@code client} null kalır ve {@link #configured()} false döner. */
	AuthServiceTokenClient(RestClient.Builder builder, String baseUrl, String tokenPath, String clientId, String clientSecret,
			Clock clock) {
		this.client = baseUrl.isBlank() ? null : builder.clone().baseUrl(baseUrl).build();
		this.tokenPath = tokenPath;
		this.clientId = clientId;
		this.clientSecret = clientSecret == null ? "" : clientSecret.strip();
		this.clock = clock;
	}

	/** Servis kimliği ve Auth adresi tanımlı değilse hiç çağrı yapılmaz ve token verilmez. */
	public boolean configured() {
		return client != null && !clientSecret.isEmpty() && !clientId.isBlank();
	}

	/**
	 * {@code audience} için {@code requiredScope} taşıyan geçerli bir Bearer token; alınamazsa boş.
	 *
	 * <p>{@code synchronized}: eşzamanlı çağrıların aynı anda Auth'a gidip önbelleği yarıştırmasını önler; Auth yavaşsa
	 * çağrılar sırayla bekler, ancak zaman aşımı {@code spring.http.clients.*} ile sınırlıdır.
	 */
	public synchronized Optional<String> token(String audience, String requiredScope) {
		// İstemci kapalıysa ya da hedef/kapsam geçersizse Auth'a hiç gidilmez.
		if (!configured() || audience == null || !AUDIENCE_PATTERN.matcher(audience).matches() || requiredScope == null) {
			return Optional.empty();
		}
		String key = audience + ' ' + requiredScope;
		Cached cached = cache.get(key);
		// Yenileme payı düşülmüş bitiş zamanı geçmediyse önbellekteki token kullanılır.
		if (cached != null && clock.instant().isBefore(cached.renewAt())) {
			return Optional.of(cached.value());
		}
		// Süresi dolan ya da hiç olmayan giriş: eski kayıt atılır, yenisi alınırsa yazılır (başarısızlık önbelleğe girmez).
		cache.remove(key);
		Optional<Cached> fresh = fetch(audience, requiredScope);
		fresh.ifPresent(value -> cache.put(key, value));
		return fresh.map(Cached::value);
	}

	/**
	 * Auth'tan yeni token ister. Yanıt yalnız şu koşulların hepsi sağlanırsa kabul edilir: HTTP 200, boş olmayan token, tür
	 * Bearer, ömür 1 ile {@value #MAX_TTL_SECONDS} sn arası ve kapsam listesinde istenen kapsam. Aksi halde (ya da bağlantı/HTTP
	 * hatasında) uyarı günlüğü yazılıp boş döner; gizli anahtar ve token günlüğe girmez.
	 */
	private Optional<Cached> fetch(String audience, String requiredScope) {
		try {
			var result = client.post().uri(tokenPath).contentType(MediaType.APPLICATION_JSON)
					.body(new TokenRequest(clientId, clientSecret, audience)).retrieve().toEntity(TokenResponse.class);
			TokenResponse body = result.getBody();
			// Yanıt biçimi ve kapsam sözleşmeye uymuyorsa token kullanılmaz: eksik kapsamlı token hedefte 403 üretirdi.
			if (result.getStatusCode().value() != 200 || body == null || body.accessToken() == null || body.accessToken().isBlank()
					|| !"Bearer".equalsIgnoreCase(body.tokenType()) || body.expiresIn() == null || body.expiresIn() < 1
					|| body.expiresIn() > MAX_TTL_SECONDS || body.scope() == null
					|| !Set.of(body.scope().split(" ")).contains(requiredScope)) {
				return reject("yanıt biçimi veya kapsam");
			}
			// Bitişten RENEW_MARGIN önce yenilenir; böylece hedefe giden token isteğin yolunda süresi dolmuş olmaz.
			Instant renewAt = clock.instant().plusSeconds(body.expiresIn()).minus(RENEW_MARGIN);
			return Optional.of(new Cached(body.accessToken(), renewAt));
		} catch (RestClientException _) {
			return reject("bağlantı veya hata yanıtı");
		}
	}

	/** Reddedilme nedenini (token/gizli anahtar değil) uyarı olarak yazar ve "token yok" sonucunu döndürür. */
	private static Optional<Cached> reject(String reason) {
		LOG.warn("Auth servis token'ı alınamadı: {}", reason);
		return Optional.empty();
	}

	/** Önbellekteki token ve bu zamandan sonra yenilenmesi gereken an (bitiş eksi {@code RENEW_MARGIN}). */
	private record Cached(String value, Instant renewAt) {

		/** Kayıt günlüğe düşse bile token sızmasın diye değer maskelenir. */
		@Override
		public String toString() {
			return "Cached[value=***, renewAt=" + renewAt + "]";
		}
	}
}
