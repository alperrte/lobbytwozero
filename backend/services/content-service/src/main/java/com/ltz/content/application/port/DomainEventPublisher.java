package com.ltz.content.application.port;

import java.util.Map;
import java.util.UUID;

/**
 * Alan olayını servisler arası teslim için kaydeder (outbox). Olay çağıranın transaction'ında yazılır: iş verisi geri alınırsa
 * olay da yazılmamış olur. Yük yalnız gerekli kimlikleri taşır; metin ve kişisel veri taşınmaz.
 */
public interface DomainEventPublisher {

	void publish(String aggregateType, UUID aggregateId, String eventType, Map<String, Object> payload);
}
