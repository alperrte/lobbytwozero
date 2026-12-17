package com.ltz.notification.infrastructure.security;

import java.time.Duration;

/** Auth Service'in kullanıcı ve servis token'ında bu servisin kullandığı alanlar. */
public final class TokenClaims {

    public static final String ACCESS_TOKEN_TYPE = "at+jwt";
    public static final String SERVICE_TOKEN_TYPE = "svc+jwt";
    public static final String SERVICE_SUBJECT_PREFIX = "svc:";
    public static final String AUTH_SERVICE_SUBJECT = "svc:auth-service";
    public static final String ACCOUNT_ID = "account_id";
    public static final String SCOPE = "scope";
    public static final String ACCOUNT_ERASE_SCOPE = "account:erase";
    public static final String EVENTS_INGEST_SCOPE = "events:ingest";
    public static final Duration SERVICE_TOKEN_MAX_LIFETIME = Duration.ofSeconds(60);
    public static final String ROLES = "roles";

    private TokenClaims() {
    }
}
