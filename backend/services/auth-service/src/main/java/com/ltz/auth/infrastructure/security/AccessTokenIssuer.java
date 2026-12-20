package com.ltz.auth.infrastructure.security;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import com.ltz.auth.domain.entity.Account;
import com.ltz.auth.domain.entity.AuthSession;
import com.ltz.auth.domain.enums.AuthMethod;
import com.ltz.auth.infrastructure.config.JwtProperties;

/** RS256 access token üretir. Roller yalnız veritabanındaki hesaptan gelir; istemci girdisi claim'e girmez. */
@Component
public class AccessTokenIssuer {

    private final JwtEncoder jwtEncoder;
    private final JwtSigningKey signingKey;
    private final JwtProperties properties;

    /** Encoder, imza anahtarı ve JWT ayarlarını alır. */
    public AccessTokenIssuer(JwtEncoder jwtEncoder, JwtSigningKey signingKey, JwtProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.signingKey = signingKey;
        this.properties = properties;
    }

    /** Hesap türü claim'i olmadan token üretir (tür bilinmiyorsa); oturum akışı {@link #issue(Account, AuthSession, String, boolean, Instant)} kullanır. */
    public IssuedAccessToken issue(Account account, AuthSession session, Instant now) {
        return issue(account, session, null, false, now);
    }

    /**
     * @param tier hesap türü ("A" | "B" | "C"); null ise tür claim'leri yazılmaz. Düz tiplerle taşınır: Hardware'in kapalı
     *             derleme kümesi bu sınıfı tek başına derler, küme dışı Auth tipine bağlanamaz.
     */
    public IssuedAccessToken issue(Account account, AuthSession session, String tier, boolean trusted, Instant now) {
        return issue(account, session, tier, trusted, false, now);
    }

    /**
     * @param adultVerified hesabın yaşı doğrulanmış ve doğrulama geri alınmamış mı. Yalnız {@code true} iken
     *                      {@link TokenClaims#ADULT_VERIFIED} yazılır; {@code false} iken claim hiç yazılmaz (fail-closed).
     *                      Düz tip: tüketici servislerin kapalı derleme kümesi bu sınıfı tek başına derler.
     */
    public IssuedAccessToken issue(Account account, AuthSession session, String tier, boolean trusted,
                                   boolean adultVerified, Instant now) {
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(account.getId().toString())
                .audience(List.of(properties.audience()))
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim(TokenClaims.SESSION_ID, session.getId().toString())
                .claim(TokenClaims.TOKEN_VERSION, account.getTokenVersion())
                .claim(TokenClaims.ROLES, account.roleCodes().stream().map(Enum::name).sorted().toList())
                .claim(TokenClaims.AUTH_METHODS, session.authMethods().stream().map(AuthMethod::claimValue).toList());
        if (tier != null) {
            claims.claim(TokenClaims.ACCOUNT_TIER, tier).claim(TokenClaims.TRUSTED, trusted);
        }
        if (adultVerified) {
            claims.claim(TokenClaims.ADULT_VERIFIED, true);
        }
        JwtClaimsSet claimSet = claims.build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256)
                .type(TokenClaims.ACCESS_TOKEN_TYPE)
                .keyId(signingKey.keyId())
                .build();
        String value = jwtEncoder.encode(JwtEncoderParameters.from(header, claimSet)).getTokenValue();
        return new IssuedAccessToken(value, expiresAt);
    }

    /** Üretilen token ve bitiş zamanı. */
    public record IssuedAccessToken(String value, Instant expiresAt) {

        /** Token log'a düşmesin diye gizlenir. */
        @Override
        public String toString() {
            return "IssuedAccessToken[value=***, expiresAt=" + expiresAt + "]";
        }
    }
}
