package com.ltz.mail.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

/** Servis token'ından çağıran adı çıkarma testleri. */
class ServiceCallerGuardTest {

    /** {@code svc:} öneki atılarak servis adı döner. */
    @Test
    void callerNameStripsTheServicePrefix() {
        assertThat(ServiceCallerGuard.callerName(token("svc:social-service"))).isEqualTo("social-service");
    }

    /** Subject'i olmayan token, NullPointer yerine erişim reddi verir. */
    @Test
    void tokenWithoutSubjectIsRejectedInsteadOfFailingWithNullPointer() {
        Jwt withoutSubject = token(null);

        assertThatThrownBy(() -> ServiceCallerGuard.callerName(withoutSubject))
                .isInstanceOf(AccessDeniedException.class);
    }

    /** Servis öneki olmayan subject reddedilir. */
    @Test
    void subjectWithoutServicePrefixIsRejected() {
        Jwt userToken = token("0b3e1c5a-0000-4000-8000-000000000001");

        assertThatThrownBy(() -> ServiceCallerGuard.callerName(userToken))
                .isInstanceOf(AccessDeniedException.class);
    }

    /** Verilen subject'li imzasız test token'ı kurar. */
    private static Jwt token(String subject) {
        Jwt.Builder builder = Jwt.withTokenValue("test-token").header("alg", "none").claim("scope", "mail:send");
        if (subject != null) {
            builder.subject(subject);
        }
        return builder.build();
    }
}
