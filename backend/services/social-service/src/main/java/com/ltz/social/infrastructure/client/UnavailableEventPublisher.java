package com.ltz.social.infrastructure.client;

import com.ltz.social.application.port.EventDeliveryException;
import com.ltz.social.application.port.EventEnvelope;
import com.ltz.social.application.port.SocialEventPublisher;

/**
 * Varsayılan uygulama: gerçek teslim yok. Her teslim reddedilir ve olay outbox'ta bekler. Gerçek gönderim için
 * {@code ltz.social.outbox.adapter} ayarı {@code community} ya da {@code services} yapılır
 * ({@code SocialApplicationConfig}); o zaman bu sınıf kullanılmaz.
 */
public class UnavailableEventPublisher implements SocialEventPublisher {

    @Override
    public void publish(EventEnvelope envelope) {
        throw new EventDeliveryException("No event delivery adapter is available");
    }
}
