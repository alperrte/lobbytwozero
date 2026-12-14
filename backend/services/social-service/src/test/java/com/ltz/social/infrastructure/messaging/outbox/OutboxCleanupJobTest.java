package com.ltz.social.infrastructure.messaging.outbox;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ltz.social.application.service.OutboxCleanup;

/** Zamanlanmış iş, silinecek kayıt olsa da olmasa da temizliği çalıştırır. */
class OutboxCleanupJobTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 3})
    void zamanlananIsTemizligiCalistirir(int deleted) {
        OutboxCleanup cleanup = mock(OutboxCleanup.class);
        when(cleanup.deleteExpired()).thenReturn(deleted);

        new OutboxCleanupJob(cleanup).run();

        verify(cleanup).deleteExpired();
    }
}
