package com.ltz.user.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ltz.user.application.service.InboxCleanupService;

import org.junit.jupiter.api.Test;

class InboxCleanupWorkerTest {

    private final InboxCleanupService cleanup = mock(InboxCleanupService.class);
    private final InboxCleanupWorker worker = new InboxCleanupWorker(cleanup);

    @Test
    void hataZamanlamayiDurdurmaz() {
        when(cleanup.purge()).thenThrow(new IllegalStateException("db")).thenReturn(3).thenReturn(0);

        assertThatCode(() -> {
            worker.run();
            worker.run();
            worker.run();
        }).doesNotThrowAnyException();

        verify(cleanup, times(3)).purge();
    }
}
