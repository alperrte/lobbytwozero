package com.ltz.game.infrastructure.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ltz.game.application.service.EmptyDescriptionService;
import com.ltz.game.application.service.GameDetailBulkService;
import com.ltz.game.application.service.LocalizedDescriptionService;
import com.ltz.game.application.service.SteamReleaseStatusService;
import com.ltz.game.application.service.SteamStoreEnrichmentService;
import com.ltz.game.application.service.SteamStoreItemService;
import com.ltz.game.application.service.SteamTypeClassificationService;
import java.io.IOException;
import java.lang.reflect.Method;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.dao.CannotAcquireLockException;

/** Arka plan zenginleştirme turları: kilit çakışması (deadlock kurbanı) ve eşzamanlı değişiklik turu düşürmez; diğer hatalar gizlenmez. */
class CatalogEnrichmentSchedulingConfigurationTest {
    private final GameDetailBulkService bulk = mock(GameDetailBulkService.class);
    private final SteamTypeClassificationService types = mock(SteamTypeClassificationService.class);
    private final SteamReleaseStatusService status = mock(SteamReleaseStatusService.class);
    private final CatalogEnrichmentSchedulingConfiguration configuration = new CatalogEnrichmentSchedulingConfiguration(bulk,
            mock(SteamStoreEnrichmentService.class), mock(SteamStoreItemService.class), mock(LocalizedDescriptionService.class),
            mock(EmptyDescriptionService.class), status, types);

    @Test void aDeadlockVictimIsRetriedOnTheNextRoundInsteadOfBubblingUp() {
        when(types.nextBatch()).thenThrow(new CannotAcquireLockException("deadlock"));
        when(bulk.bootstrapNextBatch()).thenThrow(new CannotAcquireLockException("deadlock"));
        when(status.nextBatch()).thenThrow(new CannotAcquireLockException("deadlock"));
        assertDoesNotThrow(configuration::steamTypeClassification);
        assertDoesNotThrow(configuration::bulkDetails);
        assertDoesNotThrow(configuration::steamReleaseStatus);
        verify(types).nextBatch();
    }

    @Test void otherFailuresAreNotHidden() {
        when(types.nextBatch()).thenThrow(new IllegalStateException("beklenmeyen"));
        assertThrows(IllegalStateException.class, configuration::steamTypeClassification);
    }

    @Test void catalogEnrichmentSchedulesResolveToTheirExistingDefaults() throws IOException, NoSuchMethodException {
        var properties = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        var environment = new MockEnvironment();
        environment.getPropertySources().addFirst(new PropertiesPropertySource("game", properties));

        assertSchedule(environment, "steamReleaseStatus", 1500, 55000);
        assertSchedule(environment, "steamTypeClassification", 1500, 52000);
        assertSchedule(environment, "emptyDescriptions", 3000, 70000);
        assertSchedule(environment, "localizedDescriptions", 800, 60000);
        assertSchedule(environment, "steamStoreItems", 1500, 50000);
        assertSchedule(environment, "bulkDetails", 4000, 40000);
        assertSchedule(environment, "storeEnrichment", 500, 45000);
    }

    private static void assertSchedule(MockEnvironment environment, String job, long interval, long initialDelay)
            throws NoSuchMethodException {
        Method method = CatalogEnrichmentSchedulingConfiguration.class.getMethod(job);
        Scheduled schedule = method.getAnnotation(Scheduled.class);
        assertEquals(Duration.ofMillis(interval), DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(schedule.fixedDelayString())));
        assertEquals(Duration.ofMillis(initialDelay), DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(schedule.initialDelayString())));
    }

    @Test void everyEnrichmentJobDelegatesToItsOwnService() {
        var store = mock(SteamStoreEnrichmentService.class);
        var items = mock(SteamStoreItemService.class);
        var localized = mock(LocalizedDescriptionService.class);
        var empty = mock(EmptyDescriptionService.class);
        var all = new CatalogEnrichmentSchedulingConfiguration(bulk, store, items, localized, empty, status, types);
        when(bulk.bootstrapNextBatch()).thenReturn(-1);
        when(bulk.refreshNextBatch()).thenReturn(-1);

        all.steamReleaseStatus();
        all.steamTypeClassification();
        all.emptyDescriptions();
        all.localizedDescriptions();
        all.steamStoreItems();
        all.bulkDetails();
        all.storeEnrichment();

        verify(status).nextBatch();
        verify(types).nextBatch();
        verify(empty).nextBatch();
        verify(localized).nextBatch();
        verify(items).nextBatch();
        verify(store).enrichNext();
        verify(bulk).bootstrapNextBatch();
        verify(bulk).refreshNextBatch();
    }
}
