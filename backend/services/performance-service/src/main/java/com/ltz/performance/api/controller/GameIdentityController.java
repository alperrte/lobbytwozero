package com.ltz.performance.api.controller;

import com.ltz.performance.api.dto.request.GameIdentityFinalizeRequest;
import com.ltz.performance.api.dto.request.GameIdentityOperationRequest;
import com.ltz.performance.api.dto.response.GameIdentityParticipantResponse;
import com.ltz.performance.api.dto.response.GameIdentityParticipantResponse.Reference;
import com.ltz.performance.application.service.GameIdentityParticipantService;
import com.ltz.performance.application.service.GameIdentityParticipantService.Body;
import com.ltz.performance.domain.exception.GameIdentityException;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * GAME-26 katılımcı iç API'si. Yalnız Game servis token'ı ({@code svc:game-service}, aud=performance-service, kapsam
 * {@code game-identity:prepare|finalize|read}); Gateway'e yönlendirilmez. Yetki kontrolü güvenlik zincirindedir. Performance oyuna
 * bağlı kayıtlarını saymadığı için {@code references} sayıları sabit 0'dır (bkz. {@link GameIdentityParticipantResponse}).
 */
@RestController
public class GameIdentityController {
    public static final String BASE = "/internal/v1/game-identity/operations";

    private final GameIdentityParticipantService participant;

    public GameIdentityController(GameIdentityParticipantService participant) {
        this.participant = participant;
    }

    @PostMapping(BASE + "/{operationId}/prepare")
    public GameIdentityParticipantResponse prepare(@PathVariable UUID operationId, @RequestBody GameIdentityOperationRequest request) {
        participant.prepare(operationId, body(request.contractVersion(), request.kind(), request.sourceGameId(), request.targetGameId()));
        return response(operationId, "PREPARED", request.kind(), request.sourceGameId(), request.targetGameId(), null, true);
    }

    @PostMapping(BASE + "/{operationId}/finalize")
    public GameIdentityParticipantResponse finalizeOperation(@PathVariable UUID operationId,
            @RequestBody GameIdentityFinalizeRequest request) {
        if (request.decisionVersion() == null) {
            throw new GameIdentityException(400, GameIdentityException.INVALID);
        }
        String state = participant.finalizeOperation(operationId,
                body(request.contractVersion(), request.kind(), request.sourceGameId(), request.targetGameId()),
                request.decision(), request.decisionVersion());
        return response(operationId, state, request.kind(), request.sourceGameId(), request.targetGameId(),
                request.decisionVersion(), false);
    }

    @GetMapping(BASE + "/{operationId}")
    public GameIdentityParticipantResponse status(@PathVariable UUID operationId) {
        var status = participant.status(operationId);
        return response(status.operationId(), status.state(), status.kind(), status.sourceGameId(), status.targetGameId(),
                status.decisionVersion(), true);
    }

    private static Body body(Integer contractVersion, String kind, UUID source, UUID target) {
        return new Body(contractVersion == null ? 0 : contractVersion, kind, source, target);
    }

    private static GameIdentityParticipantResponse response(UUID operationId, String state, String kind, UUID source, UUID target,
            Integer decisionVersion, boolean withReferences) {
        List<Reference> references = withReferences ? List.of(new Reference(source, 0), new Reference(target, 0)) : null;
        return new GameIdentityParticipantResponse(GameIdentityParticipantService.CONTRACT_VERSION, operationId,
                GameIdentityParticipantService.PARTICIPANT, state, references, kind, source, target, decisionVersion);
    }
}
