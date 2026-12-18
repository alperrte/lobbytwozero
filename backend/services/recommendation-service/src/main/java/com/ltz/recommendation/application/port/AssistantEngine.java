package com.ltz.recommendation.application.port;

import java.util.List;

/**
 * LTZ Rehber motoru portu; uygulama katmanını Python süreç ayrıntısından ayırır.
 */
public interface AssistantEngine {
    /** İstek/yanıt sözleşme sürümü; assistant_rules.py içindeki VERSION ile aynı kalmalıdır. */
    String CONTRACT_VERSION = "assistant-v1";
    /** Kural motoru sürümü; assistant_rules.py içindeki ALGORITHM ile aynı kalmalıdır. */
    String ALGORITHM_VERSION = "assistant-rules-v1";
    /** Yanıt mesajının üst sınırı; Python motoru bu uzunluğu aşan metin üretmez. */
    int MAX_MESSAGE_LENGTH = 1500;

    Reply advise(Input input);

    record Input(String contractVersion, String topic, String intent, String locale, boolean genreProvided,
            List<String> missingFields, String minimum, String recommended, String compatibility) {
        public Input { missingFields = List.copyOf(missingFields); }
    }
    record Reply(String contractVersion, String algorithmVersion, String topic, String intent, String locale,
            String status, String template, String message, List<String> steps, List<String> missingFields) {
        public Reply { steps = List.copyOf(steps); missingFields = List.copyOf(missingFields); }
    }
}
