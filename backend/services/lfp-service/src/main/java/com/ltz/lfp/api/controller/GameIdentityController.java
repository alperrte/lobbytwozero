package com.ltz.lfp.api.controller;

import com.ltz.lfp.api.dto.request.GameIdentityFinalizeRequest;
import com.ltz.lfp.api.dto.request.GameIdentityOperationRequest;
import com.ltz.lfp.api.dto.response.GameIdentityParticipantResponse;
import com.ltz.lfp.api.dto.response.GameIdentityParticipantResponse.Reference;
import com.ltz.lfp.application.service.GameIdentityParticipantService;
import com.ltz.lfp.application.service.GameIdentityParticipantService.Body;
import com.ltz.lfp.domain.exception.GameIdentityException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * GAME-26 katılımcı iç API'si. Yalnız Game servis token'ı ({@code svc:game-service}, aud=lfp-service, kapsam
 * {@code game-identity:prepare|finalize|read}); Gateway'e yönlendirilmez. Yetki kontrolü güvenlik zincirindedir.
 */
@RestController
public class GameIdentityController {
    public static final String BASE = "/internal/v1/game-identity/operations";

    private final GameIdentityParticipantService participant;

    public GameIdentityController(GameIdentityParticipantService participant) { this.participant = participant; }

    /** Oyun kimliği düzeltmesi öncesi Game sorar: hazırsak yazmayı engelleriz, referans varsa 409. */
    @PostMapping(BASE + "/{operationId}/prepare")
    public ResponseEntity<GameIdentityParticipantResponse> prepare(@PathVariable UUID operationId,
            @RequestBody GameIdentityOperationRequest request) {
        var result = participant.prepare(operationId,
                body(request.contractVersion(), request.kind(), request.sourceGameId(), request.targetGameId()));
        if (!result.prepared()) throw new GameIdentityException(409, result.rejectReason());
        var references = references(request.sourceGameId(), result.sourceReferences(),
                request.targetGameId(), result.targetReferences());
        return ResponseEntity.ok(response(operationId, result.state(), request.kind(), request.sourceGameId(),
                request.targetGameId(), null, references));
    }

    /** Game'in kesin kararını (COMMITTED/ABORTED) uygular. */
    @PostMapping(BASE + "/{operationId}/finalize")
    public GameIdentityParticipantResponse finalizeOperation(@PathVariable UUID operationId,
            @RequestBody GameIdentityFinalizeRequest request) {
        if (request.decisionVersion() == null) throw new GameIdentityException(400, GameIdentityException.INVALID);
        var result = participant.finalizeOperation(operationId,
                body(request.contractVersion(), request.kind(), request.sourceGameId(), request.targetGameId()),
                request.decision(), request.decisionVersion());
        return response(operationId, result.state(), request.kind(), request.sourceGameId(), request.targetGameId(),
                request.decisionVersion(), null);
    }

    /** Operasyonun buradaki durumu. */
    @GetMapping(BASE + "/{operationId}")
    public GameIdentityParticipantResponse status(@PathVariable UUID operationId) {
        var status = participant.status(operationId);
        return response(status.operationId(), status.state(), status.kind(),
                status.sourceGameId(), status.targetGameId(),
                status.decisionVersion(), references(status.sourceGameId(), status.sourceReferences(),
                        status.targetGameId(), status.targetReferences()));
    }

    /** İstekteki alanları servis gövdesine çevirir; sürüm yoksa 0 sayılır (geçersiz). */
    private static Body body(Integer contractVersion, String kind, UUID source, UUID target) {
        return new Body(contractVersion == null ? 0 : contractVersion, kind, source, target);
    }

    private static GameIdentityParticipantResponse response(UUID operationId, String state, String kind,
            UUID source, UUID target,
            Integer decisionVersion, List<Reference> references) {
        return new GameIdentityParticipantResponse(GameIdentityParticipantService.CONTRACT_VERSION, operationId,
                GameIdentityParticipantService.PARTICIPANT, state, references, kind, source, target, decisionVersion);
    }

    /** Kaynak ve hedef oyunun referans sayılarını yanıt biçimine çevirir. */
    private static List<Reference> references(UUID source, long sourceReferences, UUID target, long targetReferences) {
        return List.of(new Reference(source, sourceReferences), new Reference(target, targetReferences));
    }
}
