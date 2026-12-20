package com.ltz.game.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;

import com.ltz.game.application.mapper.GameViewMapper;
import com.ltz.game.infrastructure.persistence.repository.GameRepository;

class CatalogSearchServiceTest {

    @Test
    void searchReadsTheLastSyncTimeWithoutCountingTheCatalogue() {
        GameRepository games = mock(GameRepository.class);
        CatalogImportService imports = mock(CatalogImportService.class);
        Instant synced = Instant.parse("2026-12-01T10:00:00Z");
        when(games.searchIndex(any(), any(), any(), any(), anyBoolean(), any())).thenReturn(Page.empty());
        when(imports.lastSuccessfulAt()).thenReturn(synced);

        var response = new CatalogSearchService(games, mock(GameViewMapper.class), imports).search("portal", 0, 20);

        assertEquals(synced, response.lastSuccessfulAt());
        verify(imports, never()).status();
    }
}
