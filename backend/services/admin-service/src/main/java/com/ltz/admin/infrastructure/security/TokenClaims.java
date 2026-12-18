package com.ltz.admin.infrastructure.security;

import java.time.Duration;

/** Auth Service'in servis token'ında bu servisin kullandığı alanlar (docs-auth/servis-sozlesmeleri.md §3). */
public final class TokenClaims {

    public static final String SERVICE_TOKEN_TYPE = "svc+jwt";
    public static final String SERVICE_SUBJECT_PREFIX = "svc:";
    public static final String SCOPE = "scope";
    public static final String EVENTS_INGEST_SCOPE = "events:ingest";
    public static final Duration SERVICE_TOKEN_MAX_LIFETIME = Duration.ofSeconds(60);

    private TokenClaims() {
    }
}
