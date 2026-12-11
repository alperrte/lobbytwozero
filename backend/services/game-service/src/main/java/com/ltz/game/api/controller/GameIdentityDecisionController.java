package com.ltz.game.api.controller;

import com.ltz.game.application.service.GameIdentityCoordinator;
import com.ltz.game.application.service.GameIdentityCoordinator.Decision;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * GAME-26 kurtarma sorgusu (yalnız katılımcı servis token'ları; Gateway'e yönlendirilmez). Katılımcı, Game'e erişemediğinde ya da
 * yanıt PENDING/404 olduğunda engeli tutar; yalnız COMMITTED/ABORTED ile finalize eder. Kapsam {@code game-identity:decision:read}
 * güvenlik zincirinde, katılımcı üyeliği ({@code svc:<ad>}) burada denetlenir.
 */
@RestController
public class GameIdentityDecisionController {
    public static final String PATH = "/internal/v1/game-identity/operations/{operationId}/decision";
    private final GameIdentityCoordinator coordinator;

    public GameIdentityDecisionController(GameIdentityCoordinator coordinator) {
        this.coordinator = coordinator;
    }

    @GetMapping(PATH)
    public Decision decision(@PathVariable UUID operationId, @AuthenticationPrincipal Jwt token) {
        return coordinator.decision(operationId, token.getSubject());
    }
}
