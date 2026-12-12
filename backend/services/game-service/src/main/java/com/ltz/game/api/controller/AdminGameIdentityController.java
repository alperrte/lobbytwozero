package com.ltz.game.api.controller;

import com.ltz.game.api.dto.request.ReassignGameReferenceRequest;
import com.ltz.game.api.dto.request.SplitGameReferenceRequest;
import com.ltz.game.application.port.Actor;
import com.ltz.game.application.service.AdminGameIdentityService;
import com.ltz.game.application.service.GameIdentityCoordinator;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController @RequestMapping("/api/v1/game/admin/identity") @RequiredArgsConstructor
public class AdminGameIdentityController {
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    private final AdminGameIdentityService identity;

    @PostMapping("/reassign")
    public Map<String, Object> reassign(Actor actor, @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String key,
            @Valid @RequestBody ReassignGameReferenceRequest request) {
        return response(identity.reassign(actor, request.provider(), request.externalId(),
                request.expectedGameId(), request.targetGameId(), request.evidence(), key));
    }

    @PostMapping("/split")
    public Map<String, Object> split(Actor actor, @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String key,
            @Valid @RequestBody SplitGameReferenceRequest request) {
        return response(identity.split(actor, request.provider(), request.externalId(),
                request.expectedGameId(), request.evidence(), key));
    }

    /** Koordine edilen bir operasyonun durumu (katılımcı bazında hazırlama/teslim durumu). */
    @GetMapping("/operations/{operationId}")
    public GameIdentityCoordinator.Status status(Actor actor, @PathVariable UUID operationId) {
        return identity.status(actor, operationId);
    }

    private static Map<String, Object> response(AdminGameIdentityService.Outcome outcome) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("gameId", outcome.gameId());
        if (outcome.operationId() != null) {
            body.put("operationId", outcome.operationId());
            body.put("state", outcome.state());
        }
        return body;
    }
}
