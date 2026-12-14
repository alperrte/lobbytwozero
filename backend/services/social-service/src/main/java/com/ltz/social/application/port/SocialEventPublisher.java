package com.ltz.social.application.port;

import java.util.Set;

/**
 * Outbox'taki olayı tüketici servise iletir. Teslim edilemezse {@link EventDeliveryException} fırlatır; relay
 * olayı üstel geri çekilmeyle yeniden dener. Gerçek uygulama {@code CommunityEventPublisher}'dır
 * ({@code ltz.social.outbox.adapter=community}); adaptör seçilmedikçe {@code UnavailableEventPublisher} kullanılır.
 */
public interface SocialEventPublisher {

    /** Social'ın ürettiği tüm olay türleri. */
    Set<String> ALL_EVENT_TYPES = Set.of("FriendRequestSent", "FriendRequestAccepted", "FriendshipChanged",
            "UserBlocked", "UserUnblocked");

    void publish(EventEnvelope envelope);

    /**
     * Yayıncı şu an teslim denemeye hazır mı. Hazır değilse (ör. servis kimliği yapılandırılmamış) relay olayları
     * hiç almaz; böylece boşuna deneme hakkı yanmaz ve olay outbox'ta bekler.
     */
    default boolean isReady() {
        return true;
    }

    /**
     * Bu yayıncının alıcısı olan olay türleri. Relay yalnız bunları alır; alıcısı olmayan olay (ör. notification-service
     * hazır olana kadar arkadaşlık isteği olayları) deneme hakkı yakmadan outbox'ta bekler.
     */
    default Set<String> deliverableEventTypes() {
        return ALL_EVENT_TYPES;
    }
}
