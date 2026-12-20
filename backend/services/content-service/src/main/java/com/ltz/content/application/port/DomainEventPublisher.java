package com.ltz.content.application.port;

import java.util.Map;
import java.util.UUID;

/**
 * Alan olayını servisler arası teslim için kaydeder (outbox). Olay çağıranın transaction'ında yazılır: iş verisi geri alınırsa
 * olay da yazılmamış olur. Yük yalnız gerekli kimlikleri taşır; metin ve kişisel veri taşınmaz.
 */
public interface DomainEventPublisher {

	/**
	 * Olayı outbox'a yazar; gerçek teslimi {@code OutboxRelay} yapar. {@code aggregateType}/{@code aggregateId} olayın ait
	 * olduğu kaydı, {@code eventType} alıcının işleyeceği olay adını belirtir.
	 */
	void publish(String aggregateType, UUID aggregateId, String eventType, Map<String, Object> payload);
}
