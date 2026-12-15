package com.ltz.social.application.port;

import java.util.Set;

/**
 * Outbox'taki olayı tüketici servise iletir. Teslim edilemezse {@link EventDeliveryException} fırlatır; relay
 * olayı üstel geri çekilmeyle yeniden dener. Hangi uygulamanın kullanılacağını {@code ltz.social.outbox.adapter}
 * seçer: {@code community}, {@code services} (tüm tüketiciler) ya da varsayılan {@code UnavailableEventPublisher}.
 */
public interface SocialEventPublisher {

    /** Social'ın ürettiği tüm olay türleri. */
    Set<String> ALL_EVENT_TYPES = Set.of("FriendRequestSent", "FriendRequestAccepted", "FriendshipChanged",
            "UserBlocked", "UserUnblocked");

    /** Teslim edemezse {@link EventDeliveryException} fırlatır. */
    void publish(EventEnvelope envelope);

    /**
     * Yayıncı şu an teslim denemeye hazır mı. Hazır değilse (ör. servis kimliği yapılandırılmamış) relay olayları
     * hiç almaz; böylece boşuna deneme hakkı yanmaz ve olay outbox'ta bekler.
     */
    default boolean isReady() {
        return true;
    }

    /**
     * Bu yayıncının alıcısı olan olay türleri. Relay yalnız bunları alır; alıcısı olmayan olay deneme hakkı
     * yakmadan outbox'ta bekler.
     */
    default Set<String> deliverableEventTypes() {
        return ALL_EVENT_TYPES;
    }
}
