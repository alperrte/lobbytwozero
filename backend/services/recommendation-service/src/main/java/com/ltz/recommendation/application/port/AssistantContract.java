package com.ltz.recommendation.application.port;

/**
 * LTZ Rehber istek/yanıt sözleşmesinin sabitleri; Java tarafı ile assistant_rules.py aynı değerleri
 * kullanır.
 */
public interface AssistantContract {
    /** İstek/yanıt sözleşme sürümü; assistant_rules.py içindeki VERSION ile aynı kalmalıdır. */
    String CONTRACT_VERSION = "assistant-v1";
    /** Kural motoru sürümü; assistant_rules.py içindeki ALGORITHM ile aynı kalmalıdır. */
    String ALGORITHM_VERSION = "assistant-rules-v1";
    /** Yanıt mesajının üst sınırı; Python motoru bu uzunluğu aşan metin üretmez. */
    int MAX_MESSAGE_LENGTH = 1500;
}
