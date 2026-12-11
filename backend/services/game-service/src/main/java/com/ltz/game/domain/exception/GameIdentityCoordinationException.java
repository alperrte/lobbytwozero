package com.ltz.game.domain.exception;

import java.util.UUID;

/** GAME-26 koordinasyon hatası: HTTP durumu ve sözleşmedeki makine okunur kod (ProblemDetail {@code code}). */
public class GameIdentityCoordinationException extends RuntimeException {
    public static final String INVALID = "INVALID_GAME_IDENTITY_OPERATION";
    public static final String NOT_FOUND = "GAME_IDENTITY_OPERATION_NOT_FOUND";
    public static final String REFERENCES_EXIST = "GAME_REFERENCES_EXIST";
    public static final String IN_PROGRESS = "GAME_IDENTITY_OPERATION_IN_PROGRESS";
    public static final String IDEMPOTENCY_CONFLICT = "GAME_IDENTITY_IDEMPOTENCY_CONFLICT";
    public static final String PARTICIPANT_REJECTED = "GAME_IDENTITY_PARTICIPANT_REJECTED";
    public static final String UNAVAILABLE = "GAME_IDENTITY_COORDINATION_UNAVAILABLE";

    private final int status;
    private final String code;
    private final transient UUID operationId;

    public GameIdentityCoordinationException(int status, String code) {
        this(status, code, (UUID) null);
    }

    /** {@code operationId}: istemcinin durum sorgulayabilmesi için (varsa) ProblemDetail'e yazılır. */
    public GameIdentityCoordinationException(int status, String code, UUID operationId) {
        super(code);
        this.status = status;
        this.code = code;
        this.operationId = operationId;
    }

    /** Altta yatan hatayı (ör. DB erişimi) iz olarak korur; istemciye yalnız {@code code} döner. */
    public GameIdentityCoordinationException(int status, String code, Throwable cause) {
        super(code, cause);
        this.status = status;
        this.code = code;
        this.operationId = null;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public UUID operationId() {
        return operationId;
    }
}
