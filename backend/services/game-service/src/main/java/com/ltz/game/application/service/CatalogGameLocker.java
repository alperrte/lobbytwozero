package com.ltz.game.application.service;

import com.ltz.game.domain.entity.Game;
import com.ltz.game.domain.enums.GameOrigin;
import com.ltz.game.domain.enums.GameStatus;
import com.ltz.game.domain.enums.GameType;
import com.ltz.game.infrastructure.persistence.repository.GameExternalReferenceRepository.ClassificationRow;
import com.ltz.game.infrastructure.persistence.repository.GameProviderSyncStateRepository;
import com.ltz.game.infrastructure.persistence.repository.GameRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Toplu taramaların yazmadan önceki ortak adımı: kimlik eşleme ve katalog aktarımıyla aynı sırada (önce senkron durumu, sonra oyun satırları)
 * kilitler ve adayları kilit altında yeniden okur. Çağıranın açık işlemi (transaction) içinde kullanılır.
 */
@Component
class CatalogGameLocker {
    private final GameProviderSyncStateRepository states;
    private final GameRepository games;

    CatalogGameLocker(GameProviderSyncStateRepository states, GameRepository games) {
        this.states = states;
        this.games = games;
    }

    Map<UUID, Game> lockAndLoad(String provider, List<ClassificationRow> rows) {
        states.lockProvider(provider).orElseThrow();
        games.lockCatalogGames(provider, rows.stream().map(ClassificationRow::getExternalId).toList());
        return games.findAllById(rows.stream().map(ClassificationRow::getGameId).toList()).stream()
                .collect(Collectors.toMap(Game::getId, Function.identity()));
    }

    /** Aday seçimi ile kilit arasında durumu değişmiş olabilir: yalnız yayında, sağlayıcı kaynaklı ana oyun işlenir. */
    static boolean isActiveExternalMainGame(Game game) {
        return game != null && game.getStatus() == GameStatus.ACTIVE && game.getOrigin() == GameOrigin.EXTERNAL
                && game.getGameType() == GameType.MAIN_GAME;
    }
}
