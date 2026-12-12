package com.ltz.game.application.service;

import com.ltz.game.application.port.Actor;
import com.ltz.game.domain.enums.ActorRole;
import com.ltz.game.domain.exception.AccessForbiddenException;
import com.ltz.game.domain.exception.GameIdentityCoordinationException;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * ADMIN sınırı. Koordinasyon kapalıyken (varsayılan) güvenli girişler fail closed çalışır: yalnız kesin no-op kabul edilir, gerçek
 * taşıma/ayırma {@code FOREIGN_REFERENCE_SAFETY_UNVERIFIED} 409 verir. Koordinasyon açıkken gerçek değişiklik, kalıcı idempotency
 * anahtarıyla ve tüm katılımcıların onayıyla {@link GameIdentityCoordinator} üzerinden yapılır.
 */
@Service @RequiredArgsConstructor
public class AdminGameIdentityService {
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9._:-]{8,128}");

    private final GameIdentityService identity;
    private final GameIdentityCoordinator coordinator;

    /** İşlem sonucu; {@code operationId}/{@code state} yalnız koordine edilen (gerçek değişiklik) işlemlerde dolu olur. */
    public record Outcome(UUID gameId, UUID operationId, String state) { }

    public UUID reassign(Actor actor, String provider, String externalId, UUID expected, UUID target, String evidence) {
        return reassign(actor, provider, externalId, expected, target, evidence, null).gameId();
    }

    public UUID split(Actor actor, String provider, String externalId, UUID expected, String evidence) {
        return split(actor, provider, externalId, expected, evidence, null).gameId();
    }

    public Outcome reassign(Actor actor, String provider, String externalId, UUID expected, UUID target, String evidence,
            String idempotencyKey) {
        requireAdmin(actor);
        if (!coordinator.enabled() || expected != null && expected.equals(target)) {
            // Kesin no-op ve kapalı koordinasyon: mevcut güvenli yol (gerçek değişiklikte 409).
            return new Outcome(identity.safeReassign(provider, externalId, expected, target,
                    new GameIdentityService.Verification(actor.userId(), evidence)), null, null);
        }
        return coordinate(new GameIdentityCoordinator.Command("REASSIGN", provider, externalId, expected, target,
                requireEvidence(evidence), requireKey(idempotencyKey), actor.userId()));
    }

    public Outcome split(Actor actor, String provider, String externalId, UUID expected, String evidence, String idempotencyKey) {
        requireAdmin(actor);
        if (!coordinator.enabled()) {
            return new Outcome(identity.safeSplit(provider, externalId, expected,
                    new GameIdentityService.Verification(actor.userId(), evidence)), null, null);
        }
        return coordinate(new GameIdentityCoordinator.Command("SPLIT", provider, externalId, expected, null,
                requireEvidence(evidence), requireKey(idempotencyKey), actor.userId()));
    }

    /** Yönetici operasyon durumu (koordinasyon kapalıyken de önceki operasyonlar okunabilir). */
    public GameIdentityCoordinator.Status status(Actor actor, UUID operationId) {
        requireAdmin(actor);
        return coordinator.status(operationId);
    }

    private Outcome coordinate(GameIdentityCoordinator.Command command) {
        var result = coordinator.execute(command);
        return new Outcome(result.gameId(), result.operationId(), result.state());
    }

    private static String requireKey(String key) {
        if (key == null || !IDEMPOTENCY_KEY.matcher(key).matches()) {
            throw new GameIdentityCoordinationException(400, GameIdentityCoordinationException.INVALID);
        }
        return key;
    }

    private static String requireEvidence(String evidence) {
        if (evidence == null || evidence.strip().length() < 8 || evidence.length() > 1000) {
            throw new GameIdentityCoordinationException(400, GameIdentityCoordinationException.INVALID);
        }
        return evidence;
    }

    private void requireAdmin(Actor actor) {
        if (actor == null || !actor.has(ActorRole.ADMIN)) throw new AccessForbiddenException();
    }
}
