package com.ltz.event.infrastructure.messaging;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.ltz.event.application.port.NotificationDeliveryPort;
import com.ltz.event.application.service.EventReminderService;
import com.ltz.event.infrastructure.messaging.outbox.OutboxDispatcher;
import com.ltz.event.infrastructure.messaging.outbox.OutboxRelay;

/** Zamanlayıcıların sözleşmesi: yapılandırma yoksa çağrı yok, bir tur hatası zamanlayıcıyı durdurmaz. */
class NotificationSchedulersTest {

	@Test
	void relaySkipsWhenAuthClientIsNotConfiguredAndSurvivesBatchErrors() {
		OutboxDispatcher dispatcher = mock(OutboxDispatcher.class);
		NotificationDeliveryPort delivery = mock(NotificationDeliveryPort.class);
		OutboxRelay relay = new OutboxRelay(dispatcher, delivery);

		when(delivery.isConfigured()).thenReturn(false);
		relay.relay();
		relay.relay();
		verify(dispatcher, never()).dispatchBatch();

		when(delivery.isConfigured()).thenReturn(true);
		when(dispatcher.dispatchBatch()).thenThrow(new IllegalStateException("database down"));
		relay.relay();
		relay.relay();
		verify(dispatcher, times(2)).dispatchBatch();
	}

	@Test
	void reminderWorkerPurgesHourlyAndSurvivesErrors() {
		EventReminderService service = mock(EventReminderService.class);
		EventReminderWorker worker = new EventReminderWorker(service,
				Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC));
		when(service.scheduleDueReminders()).thenReturn(2).thenReturn(0);
		worker.run();
		worker.run();
		verify(service, times(2)).scheduleDueReminders();
		verify(service, times(1)).purgeOldReminders();

		doThrow(new IllegalStateException("database down")).when(service).scheduleDueReminders();
		worker.run();
		verify(service, times(3)).scheduleDueReminders();
	}
}
